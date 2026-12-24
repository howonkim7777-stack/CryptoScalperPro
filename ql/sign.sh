set -euo pipefail
if [[ -z "${SIGNING_KEYSTORE_B64:-}" || -z "${SIGNING_KEY_ALIAS:-}" || -z "${SIGNING_STORE_PASSWORD:-}" || -z "${SIGNING_KEY_PASSWORD:-}" ]]; then echo 'Missing persistent signing credentials';exit 1;fi
umask 077
key="$(mktemp)"
trap 'rm -f "$key"' EXIT
printf '%s' "$SIGNING_KEYSTORE_B64" | base64 --decode > "$key"
tool="$ANDROID_HOME/build-tools/35.0.0"
"$tool/apksigner" sign --ks "$key" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --out "$2" "$1"
"$tool/apksigner" verify --verbose --print-certs "$2" | tee "$2.signature.txt"
grep -qi '2487f30ab1e34da24b877e6c963cc5932eb00592f397011f9853ff59b3d14dfa' "$2.signature.txt"
"$tool/aapt" dump badging "$2" | tee "$2.badging.txt"
