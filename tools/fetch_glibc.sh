#!/usr/bin/env bash
# Ambil glibc arm64 (Ubuntu ports) tanpa root, kemas jadi assets/glibc.zip (flat, symlink sudah di-dereference).
# Cek juga semua NEEDED dari binary agy tersedia.
set -Eeuo pipefail
cd "$(dirname "$0")/.."

SUITE="${GLIBC_SUITE:-noble}"
ASSETS=app/src/main/assets
W="$PWD/work/glibc"
rm -rf "$W"; mkdir -p "$W"/{apt/state/lists/partial,apt/cache/archives/partial,debs,root,flat}

cat > "$W/apt/sources.list" <<LIST
deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] http://ports.ubuntu.com/ubuntu-ports $SUITE main
deb [arch=arm64 signed-by=/usr/share/keyrings/ubuntu-archive-keyring.gpg] http://ports.ubuntu.com/ubuntu-ports $SUITE-updates main
LIST

APT=(apt-get -o APT::Architecture=arm64 -o APT::Architectures=arm64
     -o Dir::Etc::sourcelist="$W/apt/sources.list" -o Dir::Etc::sourceparts=/dev/null
     -o Dir::State="$W/apt/state" -o Dir::State::status=/var/lib/dpkg/status
     -o Dir::Cache="$W/apt/cache" -o Acquire::Languages=none -o Debug::NoLocking=1)

"${APT[@]}" update
( cd "$W/debs" && "${APT[@]}" download libc6 libgcc-s1 libstdc++6 zlib1g )
for d in "$W"/debs/*.deb; do dpkg-deb -x "$d" "$W/root"; done

# kumpulkan semua shared library (dereference symlink) ke satu folder datar
while IFS= read -r f; do cp -L "$f" "$W/flat/$(basename "$f")"; done < <(
  find "$W/root/lib" "$W/root/usr/lib" -maxdepth 2 \( -type f -o -type l \) \
       \( -name '*.so' -o -name '*.so.*' \) 2>/dev/null | grep -E 'aarch64-linux-gnu/[^/]+$|/lib/[^/]+$' || true)
[[ -f "$W/flat/ld-linux-aarch64.so.1" ]] || { echo "ld-linux-aarch64.so.1 tidak ditemukan"; ls "$W/flat"; exit 1; }

# verifikasi NEEDED
if [[ -f work/engine/needed.txt ]]; then
  missing=0
  while read -r lib; do
    [[ -z "$lib" ]] && continue
    if [[ ! -e "$W/flat/$lib" ]]; then echo "::error::Library dibutuhkan tapi tidak ada di glibc.zip: $lib"; missing=1; fi
  done < <(sed -n 's/.*\[\(.*\)\]/\1/p' work/engine/needed.txt)
  [[ $missing -eq 0 ]] || { echo "Tambahkan paket .deb penyedia library di atas ke tools/fetch_glibc.sh"; exit 1; }
fi

rm -f "$ASSETS/glibc.zip"
( cd "$W/flat" && zip -q -9 -r "$OLDPWD/$ASSETS/glibc.zip" . )
cp /etc/ssl/certs/ca-certificates.crt "$ASSETS/cacert.pem"
echo "[OK] glibc.zip: $(du -h "$ASSETS/glibc.zip" | cut -f1), cacert.pem: $(du -h "$ASSETS/cacert.pem" | cut -f1)"
