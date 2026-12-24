#!/usr/bin/env bash
# Puts the offline speech engine and its two models into the app before a build.
set -euo pipefail
cd "$(dirname "$0")/.."
BASE=https://github.com/k2-fsa/sherpa-onnx/releases/download
ASR=sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06
KWS=sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
mkdir -p app/libs app/src/main/assets/asr app/src/main/assets/wake
curl -fsSL --retry 3 -o app/libs/sherpa-onnx.aar "$BASE/v2.0.3/sherpa-onnx-2.0.3.aar"
# Speech recogniser (English), used when the phone has no on-device recogniser of its own.
curl -fsSL --retry 3 "$BASE/asr-models/$ASR.tar.bz2" | tar xj -C "$TMP"
cp "$TMP/$ASR"/{encoder,decoder,joiner}.onnx "$TMP/$ASR/tokens.txt" app/src/main/assets/asr/
# Second recogniser (English), better with Indian accents: hears each sentence again once it has ended.
ACCENT=sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8
curl -fsSL --retry 3 "$BASE/asr-models/$ACCENT.tar.bz2" | tar xj -C "$TMP"
cp "$TMP/$ACCENT/model.int8.onnx" app/src/main/assets/asr/accent.onnx
cp "$TMP/$ACCENT/tokens.txt" app/src/main/assets/asr/accent-tokens.txt
# Wake phrase detector.
curl -fsSL --retry 3 "$BASE/kws-models/$KWS.tar.bz2" | tar xj -C "$TMP"
P=epoch-12-avg-2-chunk-16-left-64
cp "$TMP/$KWS/encoder-$P.int8.onnx" app/src/main/assets/wake/encoder.onnx
cp "$TMP/$KWS/decoder-$P.int8.onnx" app/src/main/assets/wake/decoder.onnx
cp "$TMP/$KWS/joiner-$P.int8.onnx" app/src/main/assets/wake/joiner.onnx
cp "$TMP/$KWS/tokens.txt" app/src/main/assets/wake/tokens.txt
