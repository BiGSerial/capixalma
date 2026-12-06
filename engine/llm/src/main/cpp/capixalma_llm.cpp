// Ponte JNI do motor experimental de frases (Capixalma). Mesma lógica de ml/device/probe:
// o prompt (prefixo + contexto aprendido + rascunho) vem pronto do Kotlin;
// cache de prefixo entre chamadas, B ramos com os primeiros tokens mais prováveis (com reserva
// para conectivos, branch_first.h), extensão gulosa em lote, cancelamento cooperativo e
// progresso em contagens para a tela. Nunca registra texto.
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <string>
#include <vector>

#include "branch_first.h"
#include "llama.h"

namespace {

struct Engine {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    llama_memory_t kv = nullptr;
    llama_batch batch{};
    int n_vocab = 0, n_ctx = 0, branches = 6;
    std::vector<llama_token> cached;
    std::vector<char> bad_first, linker;
    std::atomic<bool> abort{false};
    // Progresso da chamada atual, lido por outra thread (contador na tela): só contagens.
    std::atomic<int64_t> progress{0};
};

// Ramos reservados a conectivos plausíveis e margem de logit (medido em ml/device/probe:
// 2 ramos, margem 4; margem 6 já trazia continuações sem sentido).
constexpr int LINKER_BRANCHES = 2;
constexpr float LINKER_MARGIN = 4.0f;

// running(1) | tokens do contexto a calcular (16) | já calculados (16) | gerados (16)
void set_progress(Engine * e, bool running, int prompt_total, int prompt_done, int generated) {
    auto clamp = [](int v) { return (int64_t) std::min(std::max(v, 0), 0xFFFF); };
    e->progress.store(((int64_t) running << 48) | (clamp(prompt_total) << 32) | (clamp(prompt_done) << 16) | clamp(generated));
}

std::string piece(const llama_vocab * v, llama_token t) {
    char buf[256];
    int n = llama_token_to_piece(v, t, buf, sizeof buf, 0, false);
    return n > 0 ? std::string(buf, n) : std::string();
}

bool abort_cb(void * data) { return static_cast<Engine *>(data)->abort.load(); }

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_br_com_capixalma_engine_llm_NativeLlm_create(JNIEnv * env, jclass, jstring jpath, jint threads, jint n_ctx, jint branches) {
    static bool backend = false;
    if (!backend) {
        llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
        llama_backend_init();
        backend = true;
    }
    const char * path = env->GetStringUTFChars(jpath, nullptr);
    llama_model_params mp = llama_model_default_params();
    mp.load_mode = LLAMA_LOAD_MODE_MMAP;  // pesos como páginas de arquivo, descartáveis pelo sistema
    mp.use_extra_bufts = false;           // sem cópia reorganizada dos pesos (menos memória)
    llama_model * model = llama_model_load_from_file(path, mp);
    env->ReleaseStringUTFChars(jpath, path);
    if (!model) return 0;

    auto * e = new Engine();
    e->model = model;
    e->vocab = llama_model_get_vocab(model);
    e->n_vocab = llama_vocab_n_tokens(e->vocab);
    e->n_ctx = n_ctx;
    e->branches = branches;
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = n_ctx;
    cp.n_batch = 64;
    cp.n_ubatch = 64;
    cp.n_seq_max = branches;
    cp.kv_unified = true;
    cp.n_threads = cp.n_threads_batch = threads;
    cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_ENABLED;
    cp.type_k = cp.type_v = GGML_TYPE_Q8_0;
    cp.no_perf = true;
    cp.abort_callback = abort_cb;
    cp.abort_callback_data = e;
    e->ctx = llama_init_from_model(model, cp);
    if (!e->ctx) {
        llama_model_free(model);
        delete e;
        return 0;
    }
    e->kv = llama_get_memory(e->ctx);
    e->batch = llama_batch_init(64, 0, branches);
    e->bad_first.assign(e->n_vocab, 0);
    for (int t = 0; t < e->n_vocab; t++) {
        if (llama_vocab_is_control(e->vocab, t) || llama_vocab_is_eog(e->vocab, t)) { e->bad_first[t] = 1; continue; }
        std::string p = piece(e->vocab, t);
        if (p.find_first_not_of(" \t") == std::string::npos || p.find('\n') != std::string::npos) e->bad_first[t] = 1;
    }
    e->linker = capixalma::linker_tokens(e->vocab);
    return reinterpret_cast<jlong>(e);
}

extern "C" JNIEXPORT void JNICALL
Java_br_com_capixalma_engine_llm_NativeLlm_abort(JNIEnv *, jclass, jlong h) {
    if (h) reinterpret_cast<Engine *>(h)->abort.store(true);
}

extern "C" JNIEXPORT jlong JNICALL
Java_br_com_capixalma_engine_llm_NativeLlm_progress(JNIEnv *, jclass, jlong h) {
    return h ? (jlong) reinterpret_cast<Engine *>(h)->progress.load() : 0;
}

// Devolve bytes UTF-8: uma linha "S\t<novos>\t<prompt>\t<gerados>" (contagens, sem texto) e
// "<F|C>\t<texto>\n" por ramo (F = terminou, C = cortado).
extern "C" JNIEXPORT jbyteArray JNICALL
Java_br_com_capixalma_engine_llm_NativeLlm_suggest(JNIEnv * env, jclass, jlong h, jbyteArray jprompt, jint max_tokens, jint max_words) {
    auto * e = reinterpret_cast<Engine *>(h);
    if (!e) return nullptr;
    e->abort.store(false);
    // Prompt completo montado em Kotlin (prefixo fixo + mensagens aprendidas + rascunho).
    jsize len = env->GetArrayLength(jprompt);
    std::string text(len, '\0');
    env->GetByteArrayRegion(jprompt, 0, len, reinterpret_cast<jbyte *>(text.data()));

    std::vector<llama_token> prompt(text.size() + 8);
    int n = llama_tokenize(e->vocab, text.c_str(), (int) text.size(), prompt.data(), (int) prompt.size(), false, false);
    if (n <= 0) return nullptr;
    prompt.resize(n);
    const int B = e->branches;
    if ((int) prompt.size() + B * max_tokens + 1 > e->n_ctx) {
        // Rascunho longo: usa só o fim (o prefixo fixo é perdido; o cache recomeça).
        return nullptr;
    }

    size_t keep = 0;
    while (keep < e->cached.size() && keep < prompt.size() && e->cached[keep] == prompt[keep]) keep++;
    if (keep == prompt.size()) keep--;
    llama_memory_seq_rm(e->kv, 0, (llama_pos) keep, -1);
    e->cached.assign(prompt.begin(), prompt.begin() + keep);
    const int fresh = (int) (prompt.size() - keep);
    set_progress(e, true, fresh, 0, 0);
    for (size_t start = keep; start < prompt.size(); start += 64) {
        size_t end = std::min(prompt.size(), start + 64);
        e->batch.n_tokens = 0;
        for (size_t i = start; i < end; i++) {
            int j = e->batch.n_tokens++;
            e->batch.token[j] = prompt[i];
            e->batch.pos[j] = (llama_pos) i;
            e->batch.n_seq_id[j] = 1;
            e->batch.seq_id[j][0] = 0;
            e->batch.logits[j] = (i + 1 == prompt.size());
        }
        if (llama_decode(e->ctx, e->batch) != 0) {
            // Cancelado no meio do prompt: mantém o que já foi processado em blocos completos.
            llama_memory_seq_rm(e->kv, 0, (llama_pos) e->cached.size(), -1);
            set_progress(e, false, fresh, (int) (start - keep), 0);
            return nullptr;
        }
        e->cached.assign(prompt.begin(), prompt.begin() + end);
        set_progress(e, true, fresh, (int) (end - keep), 0);
    }
    const llama_pos n_past = (llama_pos) prompt.size();
    int generated = 0;

    const float * logits = llama_get_logits_ith(e->ctx, -1);
    // Texto já termina em conectivo ("de", "o", "meu"…): outro conectivo logo depois quebraria a
    // gramática ("de da", "o um") e seria descartado pelo filtro; os ramos ficam com o modelo.
    const int reserve = capixalma::ends_with_linker(prompt, e->linker) ? 0 : LINKER_BRANCHES;
    std::vector<llama_token> first = capixalma::pick_first(logits, e->n_vocab, B, e->bad_first, e->linker, reserve, LINKER_MARGIN);
    const int nb = (int) first.size();
    for (int b = 1; b < nb; b++) llama_memory_seq_cp(e->kv, 0, b, -1, -1);

    std::vector<std::string> out(nb);
    std::vector<char> done(nb, 0), finished(nb, 0);
    std::vector<llama_token> cur = first;
    bool failed = false;
    for (int step = 0; step < max_tokens && !failed; step++) {
        e->batch.n_tokens = 0;
        std::vector<int> rows(nb, -1);
        for (int b = 0; b < nb; b++) {
            if (done[b]) continue;
            if (llama_vocab_is_eog(e->vocab, cur[b])) { done[b] = finished[b] = 1; continue; }
            std::string p = piece(e->vocab, cur[b]);
            if (p.find('\n') != std::string::npos) { done[b] = finished[b] = 1; continue; }
            out[b] += p;
            int words = 0;
            bool in_word = false;
            for (char ch : out[b]) { bool sp = ch == ' '; if (!sp && !in_word) words++; in_word = !sp; }
            bool ends = !out[b].empty() && strchr(".!?", out[b].back()) != nullptr;
            if (ends) { done[b] = finished[b] = 1; continue; }
            if (words > max_words || step == max_tokens - 1) { done[b] = 1; continue; }
            int j = e->batch.n_tokens++;
            rows[b] = j;
            e->batch.token[j] = cur[b];
            e->batch.pos[j] = n_past + step;
            e->batch.n_seq_id[j] = 1;
            e->batch.seq_id[j][0] = b;
            e->batch.logits[j] = 1;
        }
        if (e->batch.n_tokens == 0) break;
        generated += e->batch.n_tokens;
        if (llama_decode(e->ctx, e->batch) != 0) { failed = true; break; }
        set_progress(e, true, fresh, fresh, generated);
        for (int b = 0; b < nb; b++) {
            if (rows[b] < 0) continue;
            const float * lg = llama_get_logits_ith(e->ctx, rows[b]);
            cur[b] = (llama_token) (std::max_element(lg, lg + e->n_vocab) - lg);
        }
    }
    // Remove os ramos; o prefixo fica na sequência 0 para a próxima chamada.
    llama_memory_seq_rm(e->kv, -1, n_past, -1);
    for (int b = 1; b < nb; b++) llama_memory_seq_rm(e->kv, b, -1, -1);
    set_progress(e, false, fresh, fresh, generated);
    if (failed) return nullptr;  // ramos já removidos; o prefixo continua válido

    std::string joined = "S\t" + std::to_string(fresh) + "\t" + std::to_string(prompt.size()) + "\t" + std::to_string(generated) + "\n";
    for (int b = 0; b < nb; b++) {
        if (out[b].empty()) continue;
        joined += finished[b] ? "F\t" : "C\t";
        joined += out[b];
        joined += '\n';
    }
    jbyteArray result = env->NewByteArray((jsize) joined.size());
    env->SetByteArrayRegion(result, 0, (jsize) joined.size(), reinterpret_cast<const jbyte *>(joined.data()));
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_br_com_capixalma_engine_llm_NativeLlm_release(JNIEnv *, jclass, jlong h) {
    auto * e = reinterpret_cast<Engine *>(h);
    if (!e) return;
    llama_batch_free(e->batch);
    llama_free(e->ctx);
    llama_model_free(e->model);
    delete e;
}
