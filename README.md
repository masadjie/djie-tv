<div align="center">

<img src="docs/ikon.svg" width="84" alt="" />

# Djie TV

**Launcher untuk TV Android.** Mengganti layar utama TV dengan tampilan 3D yang hangat, lengkap dengan TV online.

[![Rilis](https://img.shields.io/github/v/release/masadjie/djie-tv?style=flat-square&label=rilis&color=E0784A)](https://github.com/masadjie/djie-tv/releases/latest)
![Android 9 ke atas](https://img.shields.io/badge/Android_TV-9_ke_atas-3DDC84?style=flat-square&logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-tanpa_pustaka_tambahan-1B2A3F?style=flat-square)
[![Lisensi MIT](https://img.shields.io/badge/lisensi-MIT-7A4BC0?style=flat-square)](LICENSE)

[![Unduh APK Djie TV](https://img.shields.io/badge/Unduh_APK-Djie_TV-E0784A?style=for-the-badge&logo=android&logoColor=white)](https://github.com/masadjie/djie-tv/releases/latest/download/djie-tv.apk)

[Halaman web dan video](https://masadjie.github.io/djie-tv/) · [Cara memasang](#cara-memasang) · [Laporkan masalah](https://github.com/masadjie/djie-tv/issues)

<a href="https://masadjie.github.io/djie-tv/"><img src="docs/beranda.jpg" width="100%" alt="Beranda Djie TV: hitung mundur jam shalat, cuaca, dan deretan tontonan" /></a>

<sub>Ilustrasi beranda. Judul film dan nama saluran di gambar ini hanya contoh.</sub>

</div>

> [!NOTE]
> Ini versi beta dan baru dicoba di satu TV TCL (Google TV, Android 14, RAM 1 GB).

## Fitur

- **Pemandangan 3D yang ikut waktu dan cuaca.** Rumah kayu, danau, mercusuar, perkemahan, dan masjid digambar langsung oleh TV.
- **Jam shalat.** Ada hitung mundur dan pengingat adzan untuk kota pilihanmu.
- **Film dan aplikasi di satu layar.** Rekomendasi diambil dari aplikasi yang sudah terpasang di TV.
- **TV online.** 98 saluran nasional, daerah, islami, anak, dan mancanegara. Yang sedang siaran juga muncul di beranda.
- **Blokir iklan.** Alamat iklan dan pelacak di aplikasi dan situs ditolak lewat DNS. Nyalakan dari menu samping.
- **Mode cozy.** Delapan suasana tenang saat TV didiamkan.
- **Mode anak.** Orang tua memilih aplikasi dan film yang boleh dibuka, lalu menguncinya dengan PIN.
- **Pembaruan dari TV.** Djie TV memberi tahu kalau ada versi baru, dan kamu yang memutuskan kapan memasangnya.

### Suasana mode cozy

| Kabin malam | Api unggun |
|---|---|
| ![Kabin malam](docs/cozy-kabin.jpg) | ![Api unggun](docs/cozy-api.jpg) |
| **Danau senja** | **Mercusuar** |
| ![Danau senja](docs/cozy-danau.jpg) | ![Mercusuar](docs/cozy-suar.jpg) |

Empat suasana lainnya: Lentera, Hujan di kabin, Masjid malam, dan Layar gelap yang paling hemat daya.

## Cara memasang

1. Unduh [djie-tv.apk](https://github.com/masadjie/djie-tv/releases/latest/download/djie-tv.apk). Cukup satu berkas ini.
2. Salin ke flashdisk, colokkan ke TV, lalu buka APK-nya dari pengelola berkas. Izinkan pemasangan dari sumber itu saat TV bertanya.
3. Tekan tombol Home, lalu pilih **Djie TV**.
4. Mau nonton TV online? Di Djie TV, tekan kiri untuk membuka menu samping, pilih **Sumber TV**, lalu **TV online**. Djie TV mengunduh dan memasangkannya, kamu tinggal menyetujui.

Kalau Google Play Protect menawarkan pemindaian saat memasang, pilih **Pindai aplikasi**, lalu lanjutkan.

<details>
<summary><b>Memasang dari laptop lewat Wi-Fi</b></summary>

<br />

Nyalakan debugging jaringan di opsi pengembang TV, lalu jalankan:

```bash
git clone https://github.com/masadjie/djie-tv.git && cd djie-tv
./pasang.sh <IP TV> --utama
```

Matikan lagi debugging jaringan setelah selesai, supaya perangkat lain di Wi-Fi tidak bisa menyambung ke TV.

</details>

<details>
<summary><b>Tombol Home tetap membuka layar bawaan Google TV</b></summary>

<br />

```bash
./jadikan-utama.sh <IP TV>
```

Untuk mengembalikan layar bawaan:

```bash
launcher-tv/kembalikan-launcher-google.sh <IP TV>
```

</details>

<details>
<summary><b>Lupa PIN mode anak</b></summary>

<br />

```bash
launcher-tv/lupa-pin-anak.sh <IP TV>
```

</details>

## Untuk pengembang

| Folder | Isi |
|---|---|
| [`launcher-tv/`](launcher-tv) | Djie TV, launcher-nya |
| [`serambi-tv/`](serambi-tv) | Djie TV Online. Daftar salurannya di [`saluran.txt`](serambi-tv/res/raw/saluran.txt) |
| [`docs/`](docs) | Halaman web |

Butuh Android SDK (platform 34, build-tools 36.0.0) dan JDK 17 ke atas, misalnya bawaan Android Studio.

```bash
(cd launcher-tv && ./build.sh)
(cd serambi-tv && ./build.sh)
```

APK rakitanmu memakai kunci debug komputermu, jadi tidak bisa menimpa APK dari halaman rilis. Hapus dulu versi yang lama.

Untuk pembaruan, aplikasi membaca `versi.json` di rilis terbaru, paling sering tiap enam jam. Unduhan baru dimulai setelah kamu setuju, sidik SHA-256-nya dicocokkan, dan Android tetap meminta persetujuan. Berkas rilis disiapkan oleh `rilis.sh`.

## Cara kerja blokir iklan

Djie TV memakai izin VPN Android hanya untuk pertanyaan alamat situs (DNS). Pertanyaan itu diteruskan ke [AdGuard DNS](https://adguard-dns.io/) lewat sambungan terenkripsi, dan alamat iklan ditolak di sana. Bila jaringanmu menutup sambungan terenkripsi itu, dipakai DNS biasa ke AdGuard. Video, kata sandi, dan isi lalu lintas lain tidak lewat Djie TV.

- Iklan di dalam video YouTube tetap tampil, karena dikirim dari alamat yang sama dengan videonya.
- Android hanya mengizinkan satu VPN dalam satu waktu. Menyalakan VPN lain akan mematikan pemblokir ini.
- Kalau TV sudah memakai DNS pribadi, pemblokir ini tidak dipakai.
- Fitur ini mati sejak awal. Kodenya ada di [`Shield.java`](launcher-tv/src/com/kaca/launcher/Shield.java).

## Siaran, logo, dan data

- Djie TV Online memutar siaran dari alamat atau pemutar milik stasiun, dan tidak menyiarkan ulang apa pun. Saluran yang mewajibkan akun tetap mewajibkannya.
- Nama dan logo stasiun adalah milik masing-masing. Proyek ini tidak berafiliasi dengan mereka. Pemilik stasiun bisa meminta penghapusan lewat [Issues](https://github.com/masadjie/djie-tv/issues).
- Cuaca dan pencarian kota: [Open-Meteo.com](https://open-meteo.com/), gratis untuk penggunaan nonkomersial. Daftar film populer: Apple RSS.

## Lisensi

[MIT](LICENSE). Kamu boleh memakai, mengubah, dan membagikan kodenya, asalkan teks lisensinya tetap disertakan.

Lisensi ini tidak mencakup nama dan logo stasiun TV di `serambi-tv/res/drawable-nodpi/`, siaran yang diputar, serta video promosi `docs/djie-tv.mp4`.

<div align="center"><br /><sub>Dibuat di Aceh Tamiang oleh <a href="https://github.com/masadjie">@masadjie</a></sub></div>
