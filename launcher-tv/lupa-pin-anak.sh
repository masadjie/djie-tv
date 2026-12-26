#!/bin/bash
# Lupa PIN orang tua: mematikan mode anak dan menghapus PIN-nya. Pakai: ./lupa-pin-anak.sh <IP TV>
[ $# -eq 1 ] || { echo "Pakai: $0 <IP TV>"; exit 1; }
D="$1:5555"
adb connect "$D"
adb -s "$D" shell settings put global serambi_lupa_pin "$(date +%s)"
adb -s "$D" shell input keyevent KEYCODE_HOME
