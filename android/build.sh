#!/bin/sh
set -e
export JAVA_HOME=$HOME/dev/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/dev/android
BT=$SDK/build-tools/34.0.0
PLAT=$SDK/platforms/android-34/android.jar
KS=${KS:-/tmp/vk.jks}
KSPW=${KSPW:?keystore password required}
OUT=${OUT:-$HOME/dev/app-sms/build/masrofy-v1.5.apk}
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I "$PLAT" --manifest AndroidManifest.xml -R build/res.zip \
  --java build/gen --auto-add-overlay --min-sdk-version 23 --target-sdk-version 34 \
  --version-code 6 --version-name 1.5
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options -classpath "$PLAT" -d build/classes \
  $(find src build/gen -name '*.java')
$BT/d8 --lib "$PLAT" --min-api 23 --output build/dex $(find build/classes -name '*.class')
python3 - <<'PY'
import zipfile, shutil
shutil.copy('build/base.apk', 'build/unsigned.apk')
with zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
print('dex added')
PY
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks "$KS" --ks-key-alias expenses --ks-pass env:KSPW --key-pass env:KSPW --out "$OUT" build/aligned.apk
$BT/apksigner verify --print-certs "$OUT" | head -5
ls -l "$OUT"
