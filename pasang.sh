#!/bin/bash
# Memasang Djie TV dan Djie TV Online ke Android TV lewat jaringan.
# Pakai: ./pasang.sh <IP TV> [--utama]      --utama: sekaligus jadikan Djie TV layar utama
set -euo pipefail
[ $# -ge 1 ] || { echo "Pakai: $0 <IP TV> [--utama]"; exit 1; }
command -v adb >/dev/null || { echo "adb belum ada. Unduh Android SDK Platform-Tools dulu: https://developer.android.com/tools/releases/platform-tools"; exit 1; }
cd "$(dirname "$0")"
D="$1:5555"; RILIS="https://github.com/masadjie/djie-tv/releases/latest/download"
ambil() { # memakai berkas di folder ini, hasil rakitan sendiri, atau unduhan rilis terbaru
  for f in "$1" "$2"; do [ -f "$f" ] && { echo "$f"; return; }; done
  curl -fL --progress-bar -o "$1" "$RILIS/$1"; echo "$1"
}
A="$(ambil djie-tv.apk launcher-tv/build/kaca.apk)"; B="$(ambil djie-tv-online.apk serambi-tv/build/serambi-tv.apk)"
echo "Menyambung ke TV. Bila muncul pertanyaan di layar TV, pilih Izinkan."
adb connect "$D"
adb -s "$D" wait-for-device
adb -s "$D" install -r "$A"
adb -s "$D" install -r "$B"
if [ "${2:-}" = "--utama" ]; then
  adb -s "$D" shell cmd package set-home-activity com.kaca.launcher/.HomeAlias
  adb -s "$D" shell input keyevent KEYCODE_HOME
fi
echo "Selesai. Matikan lagi debugging jaringan di TV bila sudah tidak dipakai."
