#!/bin/bash
# Mengembalikan launcher Google sebagai layar utama TV. Pakai: ./kembalikan-launcher-google.sh <IP TV>
[ $# -eq 1 ] || { echo "Pakai: $0 <IP TV>"; exit 1; }
D="$1:5555"
adb connect "$D"
adb -s "$D" shell pm enable com.google.android.tungsten.setupwraith
adb -s "$D" shell pm enable com.google.android.apps.tv.launcherx
adb -s "$D" shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity
adb -s "$D" shell input keyevent KEYCODE_HOME
