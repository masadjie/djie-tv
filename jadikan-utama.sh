#!/bin/bash
# Untuk Google TV yang selalu kembali ke launcher bawaan: launcher Google dinonaktifkan (bukan dihapus).
# Membatalkannya: launcher-tv/kembalikan-launcher-google.sh <IP TV>
set -euo pipefail
[ $# -eq 1 ] || { echo "Pakai: $0 <IP TV>"; exit 1; }
D="$1:5555"
adb connect "$D"
adb -s "$D" shell pm path com.kaca.launcher >/dev/null || { echo "Djie TV belum terpasang di TV ini."; exit 1; }
adb -s "$D" shell cmd package set-home-activity com.kaca.launcher/.HomeAlias
adb -s "$D" shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb -s "$D" shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
adb -s "$D" shell input keyevent KEYCODE_HOME
