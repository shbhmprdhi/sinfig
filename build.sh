set -eu
export PATH="$ANDROID_HOME/build-tools/36.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
if ! test -f "$jar" || ! command -v aapt2 >/dev/null; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'platforms;android-36' 'build-tools;36.0.0'
fi
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar" -d "$work/classes" Main.java
d8 --min-api 31 --lib "$jar" --output "$work" "$work"/classes/in/sinfig/*.class
aapt2 compile --dir res -o "$work/resources.zip"
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o "$work/raw.apk" "$work/resources.zip"
zip -qj "$work/raw.apk" "$work/classes.dex"
zipalign -f 4 "$work/raw.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/test.p12" -storepass android -alias test -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=Sinfig Test"
apksigner sign --ks "$work/test.p12" --ks-pass pass:android --out Sinfig.apk "$work/aligned.apk"
apksigner verify --verbose Sinfig.apk
sha256sum Sinfig.apk > SHA256.txt
