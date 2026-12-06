// Escolha dos primeiros tokens dos ramos (decodificação por ramos), compartilhada entre o app
// (capixalma_llm.cpp) e a sonda do PC/aparelho (ml/device/probe).
//
// Os B tokens mais prováveis abrem os ramos. Além disso, até `reserve` ramos ficam para
// conectivos do português ("de", "um", "com", "do"…) que o PRÓPRIO modelo acha plausíveis aqui
// (logit no máximo `margin` abaixo do melhor): sem isso as frases quase sempre começam por verbo
// ou substantivo e a pessoa não acha "de um copo de água" depois de "Eu vou precisar".
#pragma once

#include <algorithm>
#include <numeric>
#include <string>
#include <vector>

#include "llama.h"

namespace capixalma {

inline const char * const LINKER_WORDS[] = {
    "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas", "com", "para", "pra", "por",
    "pelo", "pela", "a", "o", "as", "os", "um", "uma", "ao", "à", "que", "e", "meu", "minha", "sem",
};

// Marca os tokens que são exatamente " <conectivo>" (um token só, com espaço antes).
inline std::vector<char> linker_tokens(const llama_vocab * vocab) {
    std::vector<char> out(llama_vocab_n_tokens(vocab), 0);
    for (const char * word : LINKER_WORDS) {
        std::string text = std::string(" ") + word;
        llama_token tokens[4];
        int n = llama_tokenize(vocab, text.c_str(), (int) text.size(), tokens, 4, false, false);
        if (n == 1) out[tokens[0]] = 1;
    }
    return out;
}

// O contexto termina num conectivo (último token é " de", " o", " meu"…)?
inline bool ends_with_linker(const std::vector<llama_token> & prompt, const std::vector<char> & linker) {
    return !prompt.empty() && prompt.back() >= 0 && (size_t) prompt.back() < linker.size() && linker[prompt.back()];
}

inline std::vector<llama_token> pick_first(const float * logits, int n_vocab, int B, const std::vector<char> & bad,
                                           const std::vector<char> & linker, int reserve, float margin) {
    std::vector<int> idx(n_vocab);
    std::iota(idx.begin(), idx.end(), 0);
    const int scan = std::min(n_vocab, B * 8);
    std::partial_sort(idx.begin(), idx.begin() + scan, idx.end(), [&](int a, int b) { return logits[a] > logits[b]; });
    std::vector<llama_token> first;
    for (int i = 0; i < scan && (int) first.size() < B; i++) if (!bad[idx[i]]) first.push_back(idx[i]);
    if (first.empty() || reserve <= 0) return first;
    int have = 0;
    for (llama_token t : first) have += linker[t];
    const float floor = logits[first[0]] - margin;
    for (int i = 0; i < scan && have < reserve; i++) {
        const int t = idx[i];
        if (bad[t] || !linker[t] || logits[t] < floor) continue;
        if (std::find(first.begin(), first.end(), t) != first.end()) continue;
        if ((int) first.size() < B) {
            first.push_back(t);
            have++;
            continue;
        }
        // Substitui o ramo menos provável que não é conectivo.
        for (int j = (int) first.size() - 1; j >= 0; j--) {
            if (!linker[first[j]]) { first[j] = t; have++; break; }
        }
    }
    std::sort(first.begin(), first.end(), [&](llama_token a, llama_token b) { return logits[a] > logits[b]; });
    return first;
}

}  // namespace capixalma
