// Sonda de predição por ramos (Capixalma, experimental, fora do APK).
//
// Para cada rascunho (uma linha do arquivo de entrada), faz o que um Augmenter faria no app:
//   1. reaproveita o cache KV do prefixo já processado (prefixo fixo + parte comum do rascunho);
//   2. processa só os tokens novos;
//   3. abre B ramos com os B primeiros tokens mais prováveis (cópia de sequência no cache KV);
//   4. estende os ramos em lote, de forma gulosa, por até N tokens ou W palavras;
//   5. descarta os ramos do cache, mantendo o prefixo para a próxima chamada.
// Imprime latência por chamada e memória (RssAnon/RssFile/VmHWM) por etapa.
#include "ggml-backend.h"
#include "llama.h"
#include "branch_first.h"

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <string>
#include <vector>

static const char * PREFIX =
    "Mensagens curtas em português do Brasil, escritas por uma pessoa durante uma conversa do dia a dia.\nMensagem: ";

struct Mem { long anon = 0, file = 0, hwm = 0; };

static Mem mem_now() {
    Mem m;
    std::ifstream f("/proc/self/status");
    std::string line;
    while (std::getline(f, line)) {
        if (line.rfind("RssAnon:", 0) == 0) m.anon = atol(line.c_str() + 8);
        else if (line.rfind("RssFile:", 0) == 0) m.file = atol(line.c_str() + 8);
        else if (line.rfind("VmHWM:", 0) == 0) m.hwm = atol(line.c_str() + 6);
    }
    return m;
}

static void report(const char * stage) {
    Mem m = mem_now();
    printf("MEM %-14s anon=%6ld MB  file=%6ld MB  hwm=%6ld MB\n", stage, m.anon / 1024, m.file / 1024, m.hwm / 1024);
}

static std::string piece(const llama_vocab * v, llama_token t) {
    char buf[256];
    int n = llama_token_to_piece(v, t, buf, sizeof buf, 0, false);
    return n > 0 ? std::string(buf, n) : std::string();
}

static std::vector<llama_token> tokenize(const llama_vocab * v, const std::string & s) {
    std::vector<llama_token> out(s.size() + 8);
    int n = llama_tokenize(v, s.c_str(), (int) s.size(), out.data(), (int) out.size(), false, false);
    out.resize(n > 0 ? n : 0);
    return out;
}

static double ms_since(std::chrono::steady_clock::time_point t0) {
    return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
}

static int arg_int(int argc, char ** argv, const char * name, int def) {
    for (int i = 1; i + 1 < argc; i++) if (!strcmp(argv[i], name)) return atoi(argv[i + 1]);
    return def;
}

static const char * arg_str(int argc, char ** argv, const char * name, const char * def) {
    for (int i = 1; i + 1 < argc; i++) if (!strcmp(argv[i], name)) return argv[i + 1];
    return def;
}

int main(int argc, char ** argv) {
    const char * model_path = arg_str(argc, argv, "-m", nullptr);
    const char * drafts_path = arg_str(argc, argv, "-f", nullptr);
    if (!model_path || !drafts_path) {
        fprintf(stderr, "uso: llm-probe -m model.gguf -f rascunhos.txt [--mmap 1] [--repack 0|1|2] [--kvq8 1] [--fa 1]\n"
                        "       [-t 4] [-B 6] [-N 8] [-W 4] [-c 256] [--prefix-cache 1] [--quiet 0] [--linkers 0] [--linker-margin 4]\n");
        return 2;
    }
    const int use_mmap = arg_int(argc, argv, "--mmap", 1), repack = arg_int(argc, argv, "--repack", 0);
    const int kvq8 = arg_int(argc, argv, "--kvq8", 1), fa = arg_int(argc, argv, "--fa", 1);
    const int threads = arg_int(argc, argv, "-t", 4), B = arg_int(argc, argv, "-B", 6);
    const int N = arg_int(argc, argv, "-N", 8), W = arg_int(argc, argv, "-W", 4), n_ctx = arg_int(argc, argv, "-c", 256);
    const int prefix_cache = arg_int(argc, argv, "--prefix-cache", 1), quiet = arg_int(argc, argv, "--quiet", 0);
    // Ramos reservados a conectivos e margem de logit (ver engine/llm/src/main/cpp/branch_first.h).
    const int linkers = arg_int(argc, argv, "--linkers", 0), linker_margin = arg_int(argc, argv, "--linker-margin", 4);

    std::vector<std::string> drafts;
    {
        std::ifstream f(drafts_path);
        std::string line;
        while (std::getline(f, line)) if (!line.empty()) drafts.push_back(line);
    }

    if (!getenv("PROBE_LOG")) llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    report("inicio");
    llama_backend_init();

    auto t0 = std::chrono::steady_clock::now();
    llama_model_params mp = llama_model_default_params();
    mp.load_mode = use_mmap ? LLAMA_LOAD_MODE_MMAP : LLAMA_LOAD_MODE_NONE;
    mp.use_extra_bufts = repack != 0;
    // --repack 2: reorganiza só as camadas; o embedding (a maior matriz, ~1/4 do modelo)
    // fica no buffer comum, mapeado do arquivo e descartável pelo kernel.
    llama_model_tensor_buft_override overrides[] = {{"token_embd", ggml_backend_cpu_buffer_type()}, {nullptr, nullptr}};
    if (repack == 2) mp.tensor_buft_overrides = overrides;
    llama_model * model = llama_model_load_from_file(model_path, mp);
    if (!model) { fprintf(stderr, "falha ao carregar o modelo\n"); return 1; }
    const llama_vocab * vocab = llama_model_get_vocab(model);
    const int n_vocab = llama_vocab_n_tokens(vocab);
    printf("CARGA modelo %.0f ms\n", ms_since(t0));
    report("modelo");

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = n_ctx;
    cp.n_batch = 64;
    cp.n_ubatch = 64;
    cp.n_seq_max = B;
    cp.kv_unified = true;
    cp.n_threads = cp.n_threads_batch = threads;
    cp.flash_attn_type = fa ? LLAMA_FLASH_ATTN_TYPE_ENABLED : LLAMA_FLASH_ATTN_TYPE_DISABLED;
    if (kvq8) cp.type_k = cp.type_v = GGML_TYPE_Q8_0;
    cp.no_perf = true;
    llama_context * ctx = llama_init_from_model(model, cp);
    if (!ctx) { fprintf(stderr, "falha ao criar o contexto\n"); return 1; }
    llama_memory_t kv = llama_get_memory(ctx);
    report("contexto");

    // Tokens que não podem abrir um ramo (quebra de linha, vazio, controle).
    std::vector<char> bad_first(n_vocab, 0);
    for (int t = 0; t < n_vocab; t++) {
        if (llama_vocab_is_control(vocab, t) || llama_vocab_is_eog(vocab, t)) { bad_first[t] = 1; continue; }
        std::string p = piece(vocab, t);
        bool blank = p.find_first_not_of(" \t") == std::string::npos;
        if (blank || p.find('\n') != std::string::npos) bad_first[t] = 1;
    }

    const std::vector<char> linker = capixalma::linker_tokens(vocab);

    llama_batch batch = llama_batch_init(64, 0, B);
    std::vector<llama_token> cached;  // conteúdo atual da sequência 0
    std::vector<double> lat;
    std::vector<int> fresh_tokens;

    for (size_t di = 0; di < drafts.size(); di++) {
        std::string draft = drafts[di];
        while (!draft.empty() && draft.back() == ' ') draft.pop_back();
        auto tc = std::chrono::steady_clock::now();
        std::vector<llama_token> prompt = tokenize(vocab, std::string(PREFIX) + draft);
        if ((int) prompt.size() + B * N + 1 > n_ctx) { printf("pulado (contexto)\n"); continue; }

        // 1-2. Reuso do prefixo comum e processamento só dos tokens novos.
        size_t keep = 0;
        if (prefix_cache) while (keep < cached.size() && keep < prompt.size() && cached[keep] == prompt[keep]) keep++;
        if (keep == prompt.size()) keep--;  // precisa de ao menos um token para obter os logits
        llama_memory_seq_rm(kv, 0, (llama_pos) keep, -1);
        cached.assign(prompt.begin(), prompt.begin() + keep);
        fresh_tokens.push_back((int) (prompt.size() - keep));
        for (size_t start = keep; start < prompt.size(); start += 64) {
            size_t end = std::min(prompt.size(), start + 64);
            batch.n_tokens = 0;
            for (size_t i = start; i < end; i++) {
                int j = batch.n_tokens++;
                batch.token[j] = prompt[i];
                batch.pos[j] = (llama_pos) i;
                batch.n_seq_id[j] = 1;
                batch.seq_id[j][0] = 0;
                batch.logits[j] = (i + 1 == prompt.size());
            }
            if (llama_decode(ctx, batch)) { fprintf(stderr, "falha no decode\n"); return 1; }
        }
        cached = prompt;
        const llama_pos n_past = (llama_pos) prompt.size();

        // 3. Primeiros tokens dos ramos.
        const float * logits = llama_get_logits_ith(ctx, -1);
        std::vector<llama_token> first = capixalma::pick_first(logits, n_vocab, B, bad_first, linker, capixalma::ends_with_linker(prompt, linker) ? 0 : linkers, (float) linker_margin);
        const int nb = (int) first.size();
        for (int b = 1; b < nb; b++) llama_memory_seq_cp(kv, 0, b, -1, -1);

        // 4. Extensão gulosa em lote.
        std::vector<std::string> text(nb);
        std::vector<char> done(nb, 0);
        std::vector<llama_token> cur = first;
        for (int step = 0; step < N; step++) {
            batch.n_tokens = 0;
            std::vector<int> rows(nb, -1);
            for (int b = 0; b < nb; b++) {
                if (done[b]) continue;
                std::string p = piece(vocab, cur[b]);
                text[b] += p;
                int words = 0;
                bool in_word = false;
                for (char ch : text[b]) { bool sp = ch == ' '; if (!sp && !in_word) words++; in_word = !sp; }
                bool ends = !text[b].empty() && strchr(".!?", text[b].back()) != nullptr;
                if (llama_vocab_is_eog(vocab, cur[b]) || p.find('\n') != std::string::npos || ends || words > W || step == N - 1) {
                    done[b] = 1;
                    continue;
                }
                int j = batch.n_tokens++;
                rows[b] = j;
                batch.token[j] = cur[b];
                batch.pos[j] = n_past + step;
                batch.n_seq_id[j] = 1;
                batch.seq_id[j][0] = b;
                batch.logits[j] = 1;
            }
            if (batch.n_tokens == 0) break;
            if (llama_decode(ctx, batch)) { fprintf(stderr, "falha no decode\n"); return 1; }
            for (int b = 0; b < nb; b++) {
                if (rows[b] < 0) continue;
                const float * lg = llama_get_logits_ith(ctx, rows[b]);
                cur[b] = (llama_token) (std::max_element(lg, lg + n_vocab) - lg);
            }
        }

        // 5. Descarta os ramos e mantém o prefixo na sequência 0.
        llama_memory_seq_rm(kv, -1, n_past, -1);
        for (int b = 1; b < nb; b++) llama_memory_seq_rm(kv, b, -1, -1);

        double ms = ms_since(tc);
        lat.push_back(ms);
        if (!quiet) {
            printf("[%6.0f ms, %2d novos] %s ->", ms, fresh_tokens.back(), draft.c_str());
            for (auto & s : text) printf(" |%s", s.c_str());
            printf("\n");
        }
        if (di == 0) report("1a_chamada");
    }
    report("fim");

    std::vector<double> s(lat.begin() + (lat.size() > 1 ? 1 : 0), lat.end());  // ignora a 1ª (aquecimento)
    std::sort(s.begin(), s.end());
    auto pct = [&](double p) { return s.empty() ? 0.0 : s[std::min(s.size() - 1, (size_t) (p * s.size()))]; };
    double mean_new = 0;
    for (int n : fresh_tokens) mean_new += n;
    mean_new /= std::max<size_t>(1, fresh_tokens.size());
    printf("LAT chamadas=%zu p50=%.0f ms p95=%.0f ms max=%.0f ms tokens_novos_medios=%.1f\n", s.size(), pct(0.5), pct(0.95),
           s.empty() ? 0.0 : s.back(), mean_new);

    llama_batch_free(batch);
    llama_free(ctx);
    llama_model_free(model);
    llama_backend_free();
    return 0;
}
