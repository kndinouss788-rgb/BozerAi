#!/usr/bin/env bash
set -euo pipefail

ASSETS_DIR="${1:?Usage: prepare_bundled_model.sh app/src/main/assets}"
MODEL_REVISION="dd26da440ef0330c47919d1ecae0966d24022222"
MODEL_URL="https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/$MODEL_REVISION/qwen2.5-1.5b-instruct-q4_k_m.gguf?download=true"
LICENSE_URL="https://www.apache.org/licenses/LICENSE-2.0.txt"
EXPECTED_SHA256="6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e"
EXPECTED_MODEL_SIZE="1117320736"
MODEL_FILE="$ASSETS_DIR/bozer-model.gguf"
METADATA_FILE="$ASSETS_DIR/bozer-model.sha256"
LICENSE_FILE="$ASSETS_DIR/BOZER_MODEL_LICENSE.txt"

VOICE_REPO="csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
VOICE_REVISION="cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4"
VOICE_DIR="$ASSETS_DIR/bozer-voice"
VOICE_LICENSE_URL="https://huggingface.co/Supertone/supertonic-3/resolve/724fb5a/LICENSE"
SHERPA_LICENSE_URL="https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/v2.0.3/LICENSE"
VOICE_FILES=(
  "duration_predictor.int8.onnx"
  "text_encoder.int8.onnx"
  "vector_estimator.int8.onnx"
  "vocoder.int8.onnx"
  "tts.json"
  "unicode_indexer.bin"
  "voice.bin"
)

mkdir -p "$ASSETS_DIR" "$VOICE_DIR"

# A cache is trusted only after its exact size and SHA-256 are checked.
if test -s "$MODEL_FILE"; then
  MODEL_SIZE="$(stat -c%s "$MODEL_FILE")"
  MODEL_SHA256="$(sha256sum "$MODEL_FILE" | awk '{print $1}')"
  if test "$MODEL_SIZE" = "$EXPECTED_MODEL_SIZE" && test "$MODEL_SHA256" = "$EXPECTED_SHA256"; then
    echo "Pinned Qwen model cache verified."
  else
    echo "Cached Qwen file is invalid; removing it."
    rm -f "$MODEL_FILE"
  fi
fi
if test ! -s "$MODEL_FILE"; then
  echo "Downloading the pinned BOZER language model..."
  curl --fail --location --retry 5 --retry-delay 3 "$MODEL_URL" --output "$MODEL_FILE"
fi

MODEL_SIZE="$(stat -c%s "$MODEL_FILE")"
test "$MODEL_SIZE" = "$EXPECTED_MODEL_SIZE"
MODEL_SHA256="$(sha256sum "$MODEL_FILE" | awk '{print $1}')"
test "$MODEL_SHA256" = "$EXPECTED_SHA256"
printf '%s %s %s\n' "$MODEL_SHA256" "$MODEL_SIZE" "bozer-model.gguf" > "$METADATA_FILE"

if test ! -s "$LICENSE_FILE"; then
  curl --fail --location --retry 3 "$LICENSE_URL" --output "$LICENSE_FILE"
fi
test -s "$LICENSE_FILE"

echo "Preparing pinned Supertonic 3 voice assets..."
for file in "${VOICE_FILES[@]}"; do
  cached_hash=""
  if test -s "$VOICE_DIR/SHA256SUMS"; then
    cached_hash="$(awk -v f="$file" '$2==f {print $1}' "$VOICE_DIR/SHA256SUMS" | head -n 1)"
  fi
  if test -s "$VOICE_DIR/$file" && test -n "$cached_hash" && \
      printf '%s  %s\n' "$cached_hash" "$VOICE_DIR/$file" | sha256sum --check --status; then
    echo "Verified voice cache: $file"
  else
    rm -f "$VOICE_DIR/$file"
    curl --fail --location --retry 5 --retry-delay 3 \
      "https://huggingface.co/$VOICE_REPO/resolve/$VOICE_REVISION/$file?download=true" \
      --output "$VOICE_DIR/$file"
  fi
  test -s "$VOICE_DIR/$file"
done

# Reject HTML/error pages and unexpectedly truncated files before packaging.
test "$(stat -c%s "$VOICE_DIR/duration_predictor.int8.onnx")" -ge 3000000
test "$(stat -c%s "$VOICE_DIR/text_encoder.int8.onnx")" -ge 30000000
test "$(stat -c%s "$VOICE_DIR/vector_estimator.int8.onnx")" -ge 70000000
test "$(stat -c%s "$VOICE_DIR/vocoder.int8.onnx")" -ge 20000000
test "$(stat -c%s "$VOICE_DIR/tts.json")" -ge 5000
test "$(stat -c%s "$VOICE_DIR/unicode_indexer.bin")" -ge 200000
test "$(stat -c%s "$VOICE_DIR/voice.bin")" -ge 400000

if test ! -s "$VOICE_DIR/OPENRAIL-M-LICENSE.txt"; then
  curl --fail --location --retry 3 "$VOICE_LICENSE_URL" \
    --output "$VOICE_DIR/OPENRAIL-M-LICENSE.txt"
fi
if test ! -s "$VOICE_DIR/SHERPA-ONNX-APACHE-2.0-LICENSE.txt"; then
  curl --fail --location --retry 3 "$SHERPA_LICENSE_URL" \
    --output "$VOICE_DIR/SHERPA-ONNX-APACHE-2.0-LICENSE.txt"
fi
test "$(stat -c%s "$VOICE_DIR/OPENRAIL-M-LICENSE.txt")" -ge 10000
test -s "$VOICE_DIR/SHERPA-ONNX-APACHE-2.0-LICENSE.txt"

(
  cd "$VOICE_DIR"
  sha256sum "${VOICE_FILES[@]}" > SHA256SUMS
)

cat > "$VOICE_DIR/SOURCE.txt" <<EOF
BOZER offline neural voice pack
Model: Supertonic 3 int8, Sherpa-ONNX conversion
Repository: https://huggingface.co/$VOICE_REPO
Pinned revision: $VOICE_REVISION
French language code: fr
Default speaker: sid=6 (M2 masculine preset)
Runtime: sherpa-onnx v2.0.3 (Apache-2.0)
Model weights: BigScience OpenRAIL-M; see OPENRAIL-M-LICENSE.txt.
All speech synthesis is performed locally after installation.
EOF

echo "Assets verified and prepared."
echo "  language model: $MODEL_FILE ($MODEL_SIZE bytes)"
echo "  language model SHA-256: $MODEL_SHA256"
echo "  neural voice: $VOICE_DIR"
echo "  neural voice source revision: $VOICE_REVISION"
echo "  neural voice SHA-256 manifest: $VOICE_DIR/SHA256SUMS"
