# Djie TV

Aplikasi launcher (layar utama) untuk TV Android dengan pemandangan 3D, jam shalat, mode anak, dan mode cozy, ditambah **Djie TV Online** untuk menonton 98 saluran TV online.

**[Lihat halamannya, videonya, dan cara memasang](https://masadjie.github.io/djie-tv/)** · [Unduh APK Djie TV](https://github.com/masadjie/djie-tv/releases/latest/download/djie-tv.apk)

> Versi beta. Baru dicoba di satu TV TCL (Google TV, Android 14, RAM 1 GB).

## Isi

| Folder | Isinya |
|---|---|
| `launcher-tv/` | Djie TV, launcher. Java murni, tanpa pustaka tambahan |
| `serambi-tv/` | Djie TV Online. Daftar salurannya di `serambi-tv/res/raw/saluran.txt` |
| `docs/` | Halaman web |

## Memasang

```bash
./pasang.sh <IP TV> --utama
```

Bila Google TV tetap kembali ke layar bawaannya, pakai `./jadikan-utama.sh <IP TV>`. Untuk membatalkannya: `launcher-tv/kembalikan-launcher-google.sh <IP TV>`. Matikan debugging jaringan di TV setelah selesai.

## Merakit sendiri

Butuh Android SDK (platform 34, build-tools 36.0.0) dan JDK 17 ke atas, misalnya bawaan Android Studio.

```bash
(cd launcher-tv && ./build.sh)
(cd serambi-tv && ./build.sh)
```

APK rakitan sendiri memakai kunci debug komputermu, jadi tidak bisa menimpa APK dari halaman rilis. Hapus dulu versi yang lama.

## Pembaruan

Aplikasi membaca `versi.json` di rilis terbaru paling sering tiap enam jam. Unduhan dimulai setelah dipilih, sidik SHA-256 dicocokkan, dan Android tetap meminta persetujuan. `rilis.sh` menyiapkan berkas-berkasnya.

## Siaran dan logo

Djie TV Online memutar siaran dari alamat atau pemutar milik stasiun dan tidak menyiarkan ulang apa pun. Saluran yang mewajibkan akun tetap mewajibkannya. Nama dan logo stasiun adalah milik masing-masing, dan proyek ini tidak berafiliasi dengan mereka. Pemilik stasiun bisa meminta penghapusan lewat Issues.

Cuaca dan pencarian kota: [Open-Meteo.com](https://open-meteo.com/) (gratis untuk penggunaan nonkomersial). Daftar film populer: Apple RSS.

Belum ada lisensi sumber terbuka, jadi hak cipta kode tetap pada pembuatnya.
