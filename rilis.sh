#!/bin/bash
# Merakit kedua aplikasi dan menyiapkan berkas rilis beserta versi.json yang dibaca pembaruan di TV.
# Pakai: ./rilis.sh <tag, mis. v0.14> "<yang baru di Djie TV>" "<yang baru di Djie TV Online>"
set -euo pipefail
[ $# -eq 3 ] || { echo "Pakai: $0 <tag> <kabar Djie TV> <kabar Djie TV Online>"; exit 1; }
cd "$(dirname "$0")"
(cd launcher-tv && ./build.sh >/dev/null 2>&1); (cd serambi-tv && ./build.sh >/dev/null 2>&1)
rm -rf build; mkdir build
cp launcher-tv/build/kaca.apk build/djie-tv.apk; cp serambi-tv/build/serambi-tv.apk build/djie-tv-online.apk
python3 - "$@" <<'P'
import sys,re,json,hashlib
tag,a,b=sys.argv[1:4]; o={}
for pkg,man,apk,kabar in (('com.kaca.launcher','launcher-tv','djie-tv.apk',a),('com.serambi.tv','serambi-tv','djie-tv-online.apk',b)):
    m=open(man+'/AndroidManifest.xml').read()
    o[pkg]={'kode':int(re.search(r'versionCode="(\d+)"',m)[1]),'versi':re.search(r'versionName="([^"]+)"',m)[1],'url':f'https://github.com/masadjie/djie-tv/releases/download/{tag}/{apk}','sha256':hashlib.sha256(open('build/'+apk,'rb').read()).hexdigest(),'baru':kabar}
json.dump(o,open('build/versi.json','w'),ensure_ascii=False,indent=2)
P
cat build/versi.json; ls -la build
echo "Unggah: gh release create $1 build/djie-tv.apk build/djie-tv-online.apk build/versi.json"
