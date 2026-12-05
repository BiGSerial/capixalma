#!/usr/bin/env python3
"""Gera pacotes de voz Piper para o Capixalma a partir dos releases oficiais do sherpa-onnx.

Uso:
    python3 -I scripts/voice_packages.py --out build/voice-packages [--catalog]

- Baixa cada pacote de https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
  e confere o SHA-256 fixado abaixo (igual ao digest publicado pelo GitHub).
- Gera um ZIP determinístico por voz (entradas ordenadas, data fixa), com
  capixalma-voice.json. O app NÃO confia nesse manifesto: verifica cada arquivo
  contra os hashes compilados no catálogo (engine/piper/.../VoiceCatalog.kt).
- --catalog imprime os hashes para atualizar o catálogo.

Somente biblioteca padrão. Não executa nada do conteúdo baixado.
"""
import argparse
import hashlib
import io
import json
import os
import sys
import tarfile
import urllib.request
import zipfile

BASE_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"
FIXED_DATE = (2026, 1, 1, 0, 0, 0)

# Vozes elegíveis (licenças verificadas em docs/adr/0007-piper-tts.md). edresson excluída: NC-SA.
UPSTREAM = {
    "pt_BR-cadu-medium-int8": ("vits-piper-pt_BR-cadu-medium-int8.tar.bz2",
                               "78f1caf0a74cc6cb8dedaff87affd232ee653d5b0394d4cf4d2e97ecbfa5ff3d"),
    "pt_BR-cadu-medium": ("vits-piper-pt_BR-cadu-medium.tar.bz2",
                          "aba78157d4b89acc17ddef15a70f4b2474f4c189d4de6035002ac7fec9d5d303"),
    "pt_BR-jeff-medium-int8": ("vits-piper-pt_BR-jeff-medium-int8.tar.bz2",
                               "21a8883f9662c784dd5653fd9d5cb9aaae2551c70e16854e81ff4a9c96470e6a"),
    "pt_BR-jeff-medium": ("vits-piper-pt_BR-jeff-medium.tar.bz2",
                          "da4c870fc7b20600c74261b3e1dd1c816da2ce063e18c46e1f2cd86dea88f3f0"),
    "pt_BR-faber-medium-int8": ("vits-piper-pt_BR-faber-medium-int8.tar.bz2",
                                "dbc8b1d7d729fd417ea78a350ed35696c928770ac93513d3f507bd4e88eee3fd"),
    "pt_BR-faber-medium": ("vits-piper-pt_BR-faber-medium.tar.bz2",
                           "7add3f923ad6bc25ca8a192805fd1a64d1b3893e4611c4a9719545a825039a83"),
}
ESPEAK_DIR = "espeak-ng-data/"
MAX_MEMBER = 300 * 1024 * 1024


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def fetch(name: str, expected: str, cache: str) -> bytes:
    path = os.path.join(cache, name)
    if not os.path.exists(path):
        with urllib.request.urlopen(BASE_URL + name) as response, open(path + ".part", "wb") as out:
            while chunk := response.read(1 << 20):
                out.write(chunk)
        os.replace(path + ".part", path)
    with open(path, "rb") as f:
        data = f.read()
    actual = sha256(data)
    if actual != expected:
        sys.exit(f"SHA-256 divergente para {name}: {actual}")
    return data


def read_members(archive: bytes) -> dict:
    """Lê arquivos regulares do tar, sem extrair para o disco, sem links e sem caminhos absolutos."""
    files = {}
    with tarfile.open(fileobj=io.BytesIO(archive), mode="r:bz2") as tar:
        for member in tar.getmembers():
            if not member.isfile():
                continue  # ignora diretórios, links e especiais
            parts = member.name.split("/", 1)
            if len(parts) != 2 or ".." in parts[1].split("/") or parts[1].startswith("/"):
                sys.exit(f"Caminho inesperado no pacote: {member.name}")
            if member.size > MAX_MEMBER:
                sys.exit(f"Arquivo grande demais: {member.name}")
            files[parts[1]] = tar.extractfile(member).read()
    return files


def tree_hash(files: dict, prefix: str) -> str:
    lines = "".join(f"{path[len(prefix):]}\t{sha256(data)}\n" for path, data in sorted(files.items()) if path.startswith(prefix))
    return sha256(lines.encode())


def build_zip(voice_id: str, files: dict) -> bytes:
    manifest = {"format": 1, "id": voice_id}
    entries = dict(files)
    entries["capixalma-voice.json"] = (json.dumps(manifest, sort_keys=True) + "\n").encode()
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for path in sorted(entries):
            info = zipfile.ZipInfo(path, FIXED_DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            z.writestr(info, entries[path])
    return buffer.getvalue()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", required=True)
    parser.add_argument("--cache", default=None)
    parser.add_argument("--catalog", action="store_true")
    args = parser.parse_args()
    os.makedirs(args.out, exist_ok=True)
    cache = args.cache or args.out
    for voice_id, (asset, digest) in UPSTREAM.items():
        files = read_members(fetch(asset, digest, cache))
        package = build_zip(voice_id, files)
        target = os.path.join(args.out, f"capixalma-voice-{voice_id}.zip")
        with open(target, "wb") as f:
            f.write(package)
        print(f"{target}  {len(package)} bytes  sha256={sha256(package)}")
        if args.catalog:
            model = next(p for p in files if p.endswith(".onnx"))
            info = {
                "id": voice_id,
                "model": model,
                "files": {p: sha256(d) for p, d in sorted(files.items()) if not p.startswith(ESPEAK_DIR)},
                "espeakTree": tree_hash(files, ESPEAK_DIR),
                "espeakFiles": sum(1 for p in files if p.startswith(ESPEAK_DIR)),
                "installedBytes": sum(len(d) for d in files.values()),
                "packageSha256": sha256(package),
            }
            print(json.dumps(info, indent=2))


if __name__ == "__main__":
    main()
