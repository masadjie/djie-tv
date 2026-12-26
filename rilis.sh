#!/bin/bash
# Merakit kedua aplikasi dan menyiapkan berkas rilis beserta versi.json yang dibaca pembaruan di TV.
# Pakai: ./rilis.sh <tag, mis. v0.12> "<yang baru di Serambi>" "<yang baru di Serambi TV>"
set -euo pipefail
[ $# -eq 3 ] || { echo "Pakai: $0 <tag> <kabar Serambi> <kabar Serambi TV>"; exit 1; }
cd "$(dirname "$0")"
(cd launcher-tv && ./build.sh >/dev/null 2>&1); (cd serambi-tv && ./build.sh >/dev/null 2>&1)
rm -rf build; mkdir build
cp launcher-tv/build/kaca.apk build/serambi.apk; cp serambi-tv/build/serambi-tv.apk build/serambi-tv.apk
python3 - "$@" <<'P'
import sys,re,json,hashlib
tag,a,b=sys.argv[1:4]; o={}
for pkg,man,apk,kabar in (('com.kaca.launcher','launcher-tv','serambi.apk',a),('com.serambi.tv','serambi-tv','serambi-tv.apk',b)):
    m=open(man+'/AndroidManifest.xml').read()
    o[pkg]={'kode':int(re.search(r'versionCode="(\d+)"',m)[1]),'versi':re.search(r'versionName="([^"]+)"',m)[1],'url':f'https://github.com/masadjie/serambi/releases/download/{tag}/{apk}','sha256':hashlib.sha256(open('build/'+apk,'rb').read()).hexdigest(),'baru':kabar}
json.dump(o,open('build/versi.json','w'),ensure_ascii=False,indent=2)
P
cat build/versi.json; ls -la build
echo "Unggah: gh release create $1 build/serambi.apk build/serambi-tv.apk build/versi.json"
