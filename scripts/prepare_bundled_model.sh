#!/usr/bin/env bash
set -euo pipefail

ASSETS_DIR="${1:?Usage: prepare_bundled_model.sh app/src/main/assets}"
MODEL_REVISION="dd26da440ef0330c47919d1ecae0966d24022222"
MODEL_URL="https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/$MODEL_REVISION/qwen2.5-1.5b-instruct-q4_k_m.gguf?download=true"
LICENSE_URL="https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct/resolve/fb163acb387a011a0cd205b259aa1b253299a05d/LICENSE"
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

echo "Downloading the pinned BOZER language model for APK packaging..."
curl --fail --location --retry 5 --retry-delay 3 --continue-at - \
  "$MODEL_URL" --output "$MODEL_FILE"

MODEL_SIZE="$(stat -c%s "$MODEL_FILE")"
if [ "$MODEL_SIZE" != "$EXPECTED_MODEL_SIZE" ]; then
  echo "Unexpected language-model size: $MODEL_SIZE bytes (expected $EXPECTED_MODEL_SIZE)." >&2
  exit 1
fi

MODEL_SHA256="$(sha256sum "$MODEL_FILE" | awk '{print $1}')"
if [ "$MODEL_SHA256" != "$EXPECTED_SHA256" ]; then
  echo "The language-model SHA-256 does not match the pinned official file." >&2
  echo "Expected: $EXPECTED_SHA256" >&2
  echo "Received: $MODEL_SHA256" >&2
  exit 1
fi
printf '%s %s %s\n' "$MODEL_SHA256" "$MODEL_SIZE" "bozer-model.gguf" > "$METADATA_FILE"

curl --fail --location --retry 3 "$LICENSE_URL" --output "$LICENSE_FILE"
test -s "$LICENSE_FILE"

echo "Downloading the pinned Supertonic 3 French neural voice assets..."
for file in "${VOICE_FILES[@]}"; do
  curl --fail --location --retry 5 --retry-delay 3 \
    "https://huggingface.co/$VOICE_REPO/resolve/$VOICE_REVISION/$file?download=true" \
    --output "$VOICE_DIR/$file"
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

curl --fail --location --retry 3 "$VOICE_LICENSE_URL" \
  --output "$VOICE_DIR/OPENRAIL-M-LICENSE.txt"
curl --fail --location --retry 3 "$SHERPA_LICENSE_URL" \
  --output "$VOICE_DIR/SHERPA-ONNX-APACHE-2.0-LICENSE.txt"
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

echo "Bundled assets prepared:"
echo "  language model: $MODEL_FILE ($MODEL_SIZE bytes)"
echo "  language model SHA-256: $MODEL_SHA256"
echo "  neural voice: $VOICE_DIR"
echo "  neural voice source revision: $VOICE_REVISION"
echo "  neural voice SHA-256 manifest: $VOICE_DIR/SHA256SUMS"
