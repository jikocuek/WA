# Antigravity Android (APK native)

Port dari fork Termux `antigravity-cli-termux` ke **aplikasi Android mandiri** — tidak perlu Termux.

- **API key manual**: layar pertama meminta Gemini API key. Key terdeteksi otomatis dari clipboard / ketikan,
  diverifikasi ke API (akun/identitas key + jumlah model terdeteksi), lalu disimpan terenkripsi (Android Keystore).
  Bisa menyimpan beberapa akun dan berpindah lewat menu ⋮.
- **Build di GitHub**: workflow `Build APK` mengambil engine upstream terbaru, menerapkan patch VA39, membundel glibc arm64,
  membangun APK, dan merilisnya. Akun/repo GitHub terdeteksi otomatis dari konteks workflow.

## Cara build
1. Push folder ini ke repo GitHub (akun mana saja).
2. Tab **Actions → Build APK → Run workflow** (juga otomatis tiap push ke `main`).
3. Ambil APK dari **Releases** atau artifact run.
4. (Opsional, disarankan) Tambah secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` agar tanda tangan APK
   konsisten dan update bisa menimpa versi lama.

## Cara pakai
Install APK (izinkan sideload) → tempel API key (dari https://aistudio.google.com/apikey) → terminal `agy` langsung jalan.
Tombol bawah: ESC, TAB, CTRL (toggle), ^C, panah, dll.

## Cara kerja
| Komponen | Peran |
|---|---|
| `tools/fetch_engine.sh` + `patch_va39.py` | unduh binary agy linux-arm64, patch layout memori VA39 |
| `tools/fetch_glibc.sh` | glibc arm64 (loader + libc) dibundel di assets |
| `EngineInstaller` | ekstrak engine ke `filesDir` saat pertama jalan |
| `SessionHost` | jalankan `ld-linux-aarch64.so.1 --library-path … agy.va39` di PTY (Termux terminal-view) dengan `GEMINI_API_KEY` |
| `LocalProxy` | proxy CONNECT lokal; Android tak punya `/etc/resolv.conf` untuk glibc, jadi DNS dikerjakan resolver Android |
| `KeepAliveService` | menjaga proses tetap hidup di background |

## Batasan
- Hanya **arm64**, Android 7+ (disarankan 8+). CPU harus punya LSE (ARMv8.1); tanpa itu agy bisa `Illegal instruction`.
- `targetSdk=28` disengaja (agar bisa `exec` dari folder data app, seperti Termux) → hanya untuk sideload, bukan Play Store.
- Mode API key = sesi `GEMINI_API_KEY` langsung; fitur yang butuh login Google/enterprise tidak tersedia di mode ini.
- Binary agy milik Google; patut dicek ketentuan lisensinya sebelum repo/rilis dibuat publik.

Kredit patch VA39 & riset kompatibilitas: @hjotha, @Brajesh2022, wallentx.
