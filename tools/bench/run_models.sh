#!/usr/bin/env bash
# Arabic CPU benchmark — no pip, no compile, no GPU.
# Needs: python3 (stdlib), curl, tar, ~14 GB free disk, 16 GB RAM, 4 cores, 45 min.
set -euo pipefail
WORK="${WORK:-$HOME/arabic-bench}"; mkdir -p "$WORK/models"; cd "$WORK"

# 1) llama.cpp prebuilt CPU build (works on Ubuntu 22.04+; ~24 MB)
if [ ! -f ./.srv ]; then
  curl -sL -o llama.tar.gz https://github.com/ggml-org/llama.cpp/releases/download/b13171/llama-b13171-bin-ubuntu-x64.tar.gz
  mkdir -p lcpp && tar xzf llama.tar.gz -C lcpp
  SRV="$(find "$WORK/lcpp" -name llama-server -type f -print -quit)"
  [ -n "$SRV" ] || { echo "llama-server not found in tarball"; exit 1; }
  printf '%s\n' "$SRV" > ./.srv
fi
SRV="$(cat ./.srv)"
"$SRV" --version | head -2

# 2) weights (Q4_K_M). Split files: pass the -00001 shard; llama.cpp loads the rest.
dl () { # $1=url  $2=outfile  $3=approx_GB
  if [ -f "$2" ] && [ "$(stat -c%s "$2")" -gt 1000000 ]; then echo "have $2"; return; fi
  echo "downloading $2 (~$3 GB)"; curl -L --retry 3 -C - -o "$2" "$1"
}
dl https://huggingface.co/ggml-org/gemma-3-4b-it-GGUF/resolve/main/gemma-3-4b-it-Q4_K_M.gguf models/gemma-3-4b-it-Q4_K_M.gguf 2.5
dl https://huggingface.co/Qwen/Qwen2.5-7B-Instruct-GGUF/resolve/main/qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf models/qwen2.5-7b-q4km-00001-of-00002.gguf 4.0
dl https://huggingface.co/Qwen/Qwen2.5-7B-Instruct-GGUF/resolve/main/qwen2.5-7b-instruct-q4_k_m-00002-of-00002.gguf models/qwen2.5-7b-q4km-00002-of-00002.gguf 0.7
dl https://huggingface.co/bartowski/THUDM_GLM-4-9B-0414-GGUF/resolve/main/THUDM_GLM-4-9B-0414-Q4_K_M.gguf models/GLM-4-9B-0414-Q4_K_M.gguf 6.2

# 3) run one model at a time, 4 threads
run () { echo "=== $1"; python3 harness_runner.py --name "$1" --model "$2" --server "$SRV" --threads 4 --ctx 2048 --port "$3"; }
run gemma-3-4b   models/gemma-3-4b-it-Q4_K_M.gguf              8081
run qwen25-7b    models/qwen2.5-7b-q4km-00001-of-00002.gguf     8082
run glm4-9b-0414 models/GLM-4-9B-0414-Q4_K_M.gguf               8083
echo "=== done. send back: results_*.jsonl and server_*.log"
