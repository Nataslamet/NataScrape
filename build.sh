#!/bin/bash
# Build NataScrape release APK.
#
# Jalur utama di repo ini adalah build manual (aapt2 + javac + d8 +
# zipalign + apksigner) karena aplikasi ini tanpa dependensi eksternal,
# jadi tidak ada yang perlu diunduh. Project Gradle tetap disertakan
# untuk mesin normal: ./build.sh --gradle
#
# Prasyarat: JDK 17 (JAVA_HOME atau java di PATH) dan Android SDK
# platform 34 + build-tools 34.0.0 (ANDROID_HOME).
# Signing: isi env KEYSTORE_PASSWORD (dan opsional KEY_ALIAS/KEY_PASSWORD,
# KEYSTORE_FILE). Kalau file keystore belum ada, script membuatnya.
# Keystore dan password tidak boleh masuk repo.
set -e
cd "$(dirname "$0")"
PROJECT_DIR="$PWD"

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

if [ "${1:-}" = "--gradle" ]; then
  shift
  [ -f local.properties ] || echo "sdk.dir=$ANDROID_HOME" > local.properties
  GRADLE=./gradlew
  [ -x "$GRADLE" ] || GRADLE=gradle
  "$GRADLE" --no-daemon assembleRelease "$@"
  cp app/build/outputs/apk/release/app-release.apk ./NataScrape-v1.8.6.apk
  ls -lh ./NataScrape-v1.8.6.apk
  exit 0
fi

if [ -z "${KEYSTORE_PASSWORD:-}" ]; then
  echo "Isi env KEYSTORE_PASSWORD dulu untuk menandatangani APK." >&2
  echo "Contoh: KEYSTORE_PASSWORD='...' ./build.sh" >&2
  exit 1
fi
KEYSTORE_FILE="${KEYSTORE_FILE:-$PROJECT_DIR/natascrape-release.keystore}"
KEY_ALIAS="${KEY_ALIAS:-natascrape}"
KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"

echo "== siapkan resource + manifest =="
rm -rf build
mkdir -p build/res build/gen build/classes build/dex
cp -r app/src/main/res/. build/res/
# Manifest sumber tanpa atribut package (gaya AGP namespace);
# aapt2 manual butuh package, jadi disisipkan ke salinan build.
sed '0,/<manifest /s//<manifest package="com.nata.scraper" /' \
  app/src/main/AndroidManifest.xml > build/AndroidManifest.xml

echo "== aapt2 compile + link =="
"$AAPT2" compile --dir build/res -o build/compiled.zip
"$AAPT2" link -o build/app-unaligned.apk \
  --manifest build/AndroidManifest.xml \
  -I "$ANDROID_JAR" \
  -R build/compiled.zip \
  --auto-add-overlay \
  --java build/gen \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 32 \
  --version-name 1.8.6

echo "== javac =="
find build/gen app/src/main/java -name "*.java" > build/sources.txt
javac -encoding UTF-8 -source 11 -target 11 \
  -cp "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

echo "== d8 (dex) =="
jar --create --file build/classes.jar -C build/classes .
"$D8" --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex \
  build/classes.jar
ls -lh build/dex/

echo "== kemas dex =="
(cd build/dex && zip -q "$PROJECT_DIR/build/app-unaligned.apk" classes*.dex)

echo "== zipalign + tanda tangan =="
"$ZIPALIGN" -f -p 4 build/app-unaligned.apk build/app-aligned.apk
if [ ! -f "$KEYSTORE_FILE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE_FILE" -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEYSTORE_PASSWORD" -keypass "$KEY_PASSWORD" \
    -dname "CN=NataScrape, OU=NataScrape, O=Nata, L=Banjarnegara, ST=Jawa Tengah, C=ID"
fi
"$APKSIGNER" sign --ks "$KEYSTORE_FILE" \
  --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEY_PASSWORD" \
  --out build/NataScrape-signed.apk build/app-aligned.apk

echo "== verifikasi =="
"$APKSIGNER" verify --verbose build/NataScrape-signed.apk
"$ZIPALIGN" -c -p 4 build/NataScrape-signed.apk && echo "zipalign OK"
# resources.arsc wajib Stored (tidak terkompresi): targetSdk 34
# menolak APK dengan resources.arsc Deflate saat install.
python3 -c "import zipfile,sys; z=zipfile.ZipFile('build/NataScrape-signed.apk'); i=z.getinfo('resources.arsc'); sys.exit(0 if i.compress_type==zipfile.ZIP_STORED else 'resources.arsc tidak Stored!')" && echo "resources.arsc Stored OK"
"$AAPT2" dump badging build/NataScrape-signed.apk | head -n 8
cp build/NataScrape-signed.apk ./NataScrape-v1.8.6.apk
ls -lh ./NataScrape-v1.8.6.apk
echo "BUILD OK"
