#!/usr/bin/env bash
# Builds build/archtv-launcher.apk with the Android SDK's own tools: no Gradle, nothing downloaded.
#
# Needs a JDK (11 or newer), Python 3, and the Android SDK in $ANDROID_HOME (else /opt/android-sdk) with
# one platform and one build-tools. The newest of each is used.
#
# Signing: the key is $KEYSTORE (else ~/.config/archtv/archtv.jks), its password is in the file next to
# it ending in .pass. If there is no key yet, one is made with a random password. Keep both files: an
# update only installs over a version signed with the same key.
#
# build.local.sh, if there is one, is read first. It can set AAPT2 and ZIPALIGN, for a computer the
# SDK's own don't run on.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
KS="${KEYSTORE:-$HOME/.config/archtv/archtv.jks}"
KS_ALIAS="${KEY_ALIAS:-archtv}"
BUILD="$ROOT/build"
OUT="$BUILD/archtv-launcher.apk"

die() { echo "build.sh: $*" >&2; exit 1; }
newest() { printf '%s\n' "$@" | sort -V | tail -1; }

BT="$(newest "$SDK"/build-tools/*)"
PLATFORM="$(newest "$SDK"/platforms/*)/android.jar"
[[ -d $BT ]] || die "no build-tools in $SDK (set ANDROID_HOME)"
[[ -f $PLATFORM ]] || die "no platform in $SDK (set ANDROID_HOME)"
AAPT2="$BT/aapt2"
ZIPALIGN="$BT/zipalign"
# shellcheck source=/dev/null
[[ ! -f $ROOT/build.local.sh ]] || . "$ROOT/build.local.sh"
for t in javac keytool python3; do command -v "$t" >/dev/null || die "$t is missing"; done

PASS="${KS%.*}.pass"
if [[ ! -f $KS ]]; then
  [[ ! -e $PASS ]] || die "$PASS is there but its key $KS isn't"
  echo "making a signing key: $KS"
  mkdir -p "$(dirname "$KS")"
  (umask 077; python3 -c 'import secrets; print(secrets.token_urlsafe(24))' > "$PASS")
  keytool -genkeypair -keystore "$KS" -storepass:file "$PASS" -alias "$KS_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=$KS_ALIAS"
  chmod 600 "$KS"
fi
[[ -f $PASS ]] || die "put the password of $KS in $PASS"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "[1/5] resources"
"$AAPT2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"

echo "[2/5] apk"
"$AAPT2" link -o "$BUILD/app.apk" -I "$PLATFORM" --manifest "$ROOT/AndroidManifest.xml" \
  --java "$BUILD/gen" -A "$ROOT/assets" --auto-add-overlay "$BUILD/res.zip"

echo "[3/5] java"
mapfile -t java < <(find "$ROOT/src" "$BUILD/gen" -name '*.java' | sort)
javac --release 11 -nowarn -Xlint:-options -cp "$PLATFORM" -d "$BUILD/classes" "${java[@]}"

echo "[4/5] dex"
mapfile -t classes < <(find "$BUILD/classes" -name '*.class' | sort)
"$BT/d8" --lib "$PLATFORM" --min-api 28 --output "$BUILD/dex" "${classes[@]}"
python3 -c 'import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "a", zipfile.ZIP_DEFLATED) as z: z.write(sys.argv[2], "classes.dex")' \
  "$BUILD/app.apk" "$BUILD/dex/classes.dex"

echo "[5/5] align and sign"
"$ZIPALIGN" -f 4 "$BUILD/app.apk" "$BUILD/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$KS_ALIAS" --ks-pass "file:$PASS" \
  --out "$OUT" "$BUILD/aligned.apk"
rm -f "$BUILD/app.apk" "$BUILD/aligned.apk" "$BUILD/res.zip" "$OUT.idsig"
echo "done: $OUT"
