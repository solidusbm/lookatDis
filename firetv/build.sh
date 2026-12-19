#!/bin/bash
# Build firetv/app into firetv/out/lookatdis.apk inside the android-build Docker image (home-03, ~/tv/sdk/Dockerfile:
# JDK 17 + platform 34). No Gradle: aapt2 → javac → d8 → zipalign → apksigner. The signing key is created on first use
# and kept in keys/ (NOT in git): lose it and the next install needs an uninstall first.
# From the code box:  firetv/deploy.sh  copies the source to home-03, runs this there and brings the APK back.
set -euo pipefail
cd "$(dirname "$0")"; mkdir -p out keys
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD:/src" -w /src android-build bash -euo pipefail -c '
  SDK=/opt/android; AJ=$SDK/platforms/android-34/android.jar; BT=$SDK/build-tools/34.0.0
  rm -rf out/build && mkdir -p out/build/res out/build/gen out/build/classes
  $BT/aapt2 compile --dir app/res -o out/build/res/res.zip
  $BT/aapt2 link -o out/build/unsigned.apk -I $AJ --manifest app/AndroidManifest.xml -A app/assets --java out/build/gen out/build/res/res.zip --auto-add-overlay
  javac --release 11 -encoding UTF-8 -nowarn -cp $AJ -d out/build/classes $(find app/src out/build/gen -name "*.java")
  $BT/d8 --release --min-api 25 --lib $AJ --output out/build $(find out/build/classes -name "*.class")
  (cd out/build && jar -uMf unsigned.apk classes.dex)
  $BT/zipalign -f 4 out/build/unsigned.apk out/build/aligned.apk
  [ -f keys/lookatdis.jks ] || keytool -genkeypair -keystore keys/lookatdis.jks -storepass lookatdis -keypass lookatdis -alias lookatdis -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=lookatDis, O=sastx" >/dev/null
  $BT/apksigner sign --ks keys/lookatdis.jks --ks-pass pass:lookatdis --key-pass pass:lookatdis --out out/lookatdis.apk out/build/aligned.apk
  $BT/apksigner verify out/lookatdis.apk && ls -la out/lookatdis.apk'
