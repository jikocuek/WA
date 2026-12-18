#!/usr/bin/env bash
# Ambil binary agy linux-arm64 terbaru dari manifest resmi, terapkan patch VA39,
# taruh di app/src/main/assets. Dipakai di CI (butuh: curl jq tar python3 readelf).
set -Eeuo pipefail
cd "$(dirname "$0")/.."

MANIFEST_URL="${MANIFEST_URL:-https://antigravity-cli-auto-updater-974169037036.us-central1.run.app/manifests/linux_arm64.json}"
ASSETS=app/src/main/assets
W=work/engine
rm -rf "$W"; mkdir -p "$W" "$ASSETS"

echo "[..] Ambil manifest: $MANIFEST_URL"
manifest=$(curl -fsSL "$MANIFEST_URL")
ver=$(jq -r .version <<<"$manifest")
url=$(jq -r .url <<<"$manifest")
[[ -n "$ver" && "$ver" != null && -n "$url" && "$url" != null ]] || { echo "Manifest tidak valid"; exit 1; }
if [[ -n "${AGY_VERSION_OVERRIDE:-}" ]]; then ver="$AGY_VERSION_OVERRIDE"; fi
echo "[..] Versi upstream: v$ver"

curl -fsSL -o "$W/agy.tar.gz" "$url"
tar -xzf "$W/agy.tar.gz" -C "$W"
if   [[ -f "$W/antigravity" ]]; then BIN="$W/antigravity"
elif [[ -f "$W/agy"         ]]; then BIN="$W/agy"
else echo "Binary tidak ditemukan di arsip:"; ls -la "$W"; exit 1; fi

echo "[..] Library yang dibutuhkan binary (NEEDED):"
readelf -d "$BIN" | grep NEEDED | tee "$W/needed.txt" || true

python3 tools/patch_va39.py "$BIN" "$ASSETS/agy.va39"
echo "${ver}-${GITHUB_RUN_NUMBER:-0}" > "$ASSETS/engine.version"
echo "$ver" > "$W/version.txt"
if [[ -n "${GITHUB_ENV:-}" ]]; then echo "AGY_VERSION=$ver" >> "$GITHUB_ENV"; fi
echo "[OK] Engine siap: $(du -h "$ASSETS/agy.va39" | cut -f1)"
