"""
Motor GGUF via llama-server local (127.0.0.1), para medir a qualidade do modelo QUANTIZADO
com a mesma decodificação por ramos usada no tablet. Sem rede externa; servidor encerrado no fim.
"""
from __future__ import annotations

import json
import socket
import subprocess
import time
import urllib.request

from .engines import PREFIX, SENTENCE_END, Timed, drop_dangling, mix


def _free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


class GGUFEngine(Timed):
    def __init__(self, name: str, server_bin: str, model: str, branches: int = 6, max_new_tokens: int = 8,
                 max_words: int = 4, threads: int = 8):
        super().__init__()
        self.name, self.branches, self.max_new_tokens, self.max_words = name, branches, max_new_tokens, max_words
        self.port = _free_port()
        self.proc = subprocess.Popen(
            [server_bin, "-m", model, "--host", "127.0.0.1", "--port", str(self.port), "-c", "1024", "-np", "1",
             "-t", str(threads), "--offline", "--no-webui"],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        )
        for _ in range(300):
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{self.port}/health", timeout=1) as r:
                    if r.status == 200:
                        break
            except OSError:
                time.sleep(0.2)
        else:
            raise RuntimeError("llama-server não iniciou")
        self._suggest("Oi", 3)

    def _post(self, path: str, body: dict) -> dict:
        req = urllib.request.Request(f"http://127.0.0.1:{self.port}{path}", data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.loads(r.read())

    def _suggest(self, text: str, k: int) -> list[str]:
        base = text.rstrip(" ")
        prompt_ids = self._post("/tokenize", {"content": PREFIX + base})["tokens"]
        first = self._post("/completion", {"prompt": prompt_ids, "n_predict": 1, "n_probs": self.branches * 3,
                                           "temperature": 0, "cache_prompt": True, "post_sampling_probs": False})
        tops = first["completion_probabilities"][0]["top_logprobs"]
        conts = []
        picked = 0
        for top in tops:
            piece = top["token"]
            if "\n" in piece or not piece.strip() or piece.startswith("<|"):
                continue
            picked += 1
            if picked > self.branches:
                break
            rest = self._post("/completion", {"prompt": prompt_ids + [top["id"]], "n_predict": self.max_new_tokens - 1,
                                              "temperature": 0, "cache_prompt": True, "stop": ["\n"]})
            piece = piece + rest["content"]
            finished = rest.get("stop_type") in {"eos", "word"} or piece.rstrip()[-1:] in SENTENCE_END
            # Mesma regra de corte do HFEngine._branch.
            for i, ch in enumerate(piece):
                if ch in SENTENCE_END and (i + 1 == len(piece) or piece[i + 1] == " "):
                    piece, finished = piece[: i + 1], True
                    break
            lead = piece[: len(piece) - len(piece.lstrip())]
            body = piece.strip().split()
            ended = piece.rstrip()[-1:] in SENTENCE_END
            truncated = len(body) > self.max_words or (not finished and not ended and len(body) > 1)
            if len(body) > self.max_words:
                body = body[: self.max_words]
            elif not finished and not ended and len(body) > 1:
                body = body[:-1]
            if truncated:
                body = drop_dangling(body)
            c = (lead + " ".join(body)).rstrip(" ,;:")
            if c.strip() and c not in conts:
                conts.append(c)
        return mix(base, conts, k)

    def close(self):
        self.proc.terminate()
        self.proc.wait(timeout=10)
