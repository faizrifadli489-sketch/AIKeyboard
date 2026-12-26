# AI Keyboard

Keyboard Android bergaya Gboard dengan fitur AI (lewat [Kiosapi](https://api.kiosapi.id) atau
endpoint lain yang kompatibel dengan OpenAI).

## Pasang

1. Di GitHub buka tab **Actions** → run **Build APK** terbaru → unduh artifact `ai-keyboard-debug`
   → extract → install `app-debug.apk` (izinkan "Install from unknown sources").
   > Kalau muncul "App not installed", uninstall dulu versi lama (lihat *Update tanpa uninstall*).
2. Buka aplikasi **AI Keyboard** dari daftar aplikasi.
3. Tekan **1. Aktifkan AI Keyboard**, lalu **2. Pilih sebagai keyboard**.
4. Isi **API key** di bagian AI, lalu tekan **Tes koneksi AI**.

API key sekarang diisi di aplikasi, **tidak lagi ditanam di APK**. Secret `KIOSAPI_KEY` di GitHub
sudah tidak dipakai dan boleh dihapus. Kalau dulu pernah build dengan secret itu, sebaiknya ganti
key-nya: APK dari repo publik bisa diunduh orang lain, dan key di dalamnya bisa dibongkar.

## Fitur

**Mengetik**
- Saran kata Indonesia + Inggris, koreksi salah ketik, prediksi kata berikutnya.
- Belajar dari ketikanmu (disimpan di HP saja).
- Singkatan buatan sendiri, mis. `rek=BCA 123456`.
- Tekan lama tombol untuk angka/simbol (`q`→1, `a`→@, dst.).
- Geser di spasi untuk pindah kursor, tahan spasi untuk ganti keyboard.
- Tahan ⌫ untuk hapus terus; lama-lama per kata.
- Huruf besar otomatis, Caps Lock (tekan ⇧ dua kali), dua spasi jadi titik.
- Tombol Enter menyesuaikan kolom (cari, kirim, lanjut, selesai).
- Layout angka untuk kolom nomor/telepon, tombol `@` dan `/` untuk email dan alamat web.

**AI** (tombol ✨ dan 💬)
- Rapikan, Formal, Santai, Sopan, Singkat, Panjangkan, Terjemahkan (ID ↔ EN), Kasih emoji.
- Satu perintah buatanmu sendiri (⚡).
- Berlaku untuk teks yang diblok, atau teks sebelum kursor. Bisa **Urungkan**.
- **Balas pesan**: copy pesan orang → dapat 3 pilihan balasan.
- **Tanya AI**: obrolan berlanjut, bisa salin atau sisipkan jawabannya.

**Lainnya**
- Ketik pakai suara (🎙).
- Riwayat klip dengan pin.
- Emoji per kategori + yang terakhir dipakai.
- Tema Gelap, Terang, AMOLED, Biru Laut, atau ikuti sistem. Tinggi tombol dan baris angka bisa diatur.

## Privasi

- Teks dikirim ke server AI **hanya** saat kamu menekan tombol AI.
- Di kolom password: AI, suara, saran, belajar kata, dan riwayat klip dimatikan.
- Di mode incognito (yang memintanya ke keyboard): tidak belajar kata dan tidak menyimpan klip.
- Klip yang ditandai sensitif oleh aplikasi lain tidak disimpan.
- Data aplikasi tidak ikut backup cloud.
- Ketik suara memakai pengenal suara bawaan HP (bisa mengirim audio ke penyedianya).

## Update tanpa uninstall (opsional)

Tiap build GitHub Actions memakai tanda tangan debug baru, jadi APK baru sering tidak bisa
menimpa yang lama. Supaya bisa, buat keystore **sekali** (mis. di Termux, `pkg install openjdk-17`):

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Debug"
base64 -w0 debug.keystore
```

Simpan hasil `base64` sebagai secret `DEBUG_KEYSTORE_BASE64` di **Settings → Secrets and variables →
Actions**. Jangan commit file keystore-nya ke repo.

## Struktur kode

```
app/src/main/java/com/fallz/aikeyboard/
  AIKeyboardService.kt   alur utama keyboard
  SettingsActivity.kt    halaman pengaturan
  core/                  logika murni (teks, saran, layout, prompt AI), ada unit test-nya
  ui/                    papan tombol, panel, tema
  ai/  data/  voice/     klien API, penyimpanan, dikte suara
```

Build lokal: `gradle testDebugUnitTest assembleDebug` (Gradle 8.7, JDK 17).
