#!/bin/bash
# Renders the app's screens on a PC with Paparazzi: no phone or emulator needed.
#
#   bash preview/run.sh :app:recordPaparazziDebug            # all pictures
#   bash preview/run.sh :app:recordPaparazziDebug --tests 'ru.negasni.WidgetTest'
#
# Needs JDK 21 (JAVA_HOME), Gradle 9.3+ (GRADLE, default "gradle" on PATH) and the
# Android SDK with platform 36 + build-tools 36.1 (ANDROID_HOME, or preview/local.properties).
# Android tools dislike non-ASCII paths: if the repo lives under one, set WORK to an
# ASCII folder and the project is assembled there. Pictures land in
# <WORK>/app/src/test/snapshots/images.
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(dirname "$HERE")"
WORK="${WORK:-$HERE}"
GRADLE="${GRADLE:-gradle}"
if [ "$WORK" != "$HERE" ]; then
    mkdir -p "$WORK/app/src/test"
    cp "$HERE/settings.gradle" "$HERE/gradle.properties" "$WORK/"
    cp "$HERE/app/build.gradle" "$WORK/app/"
    rm -rf "$WORK/app/src/test/kotlin"
    cp -r "$HERE/app/src/test/kotlin" "$WORK/app/src/test/kotlin"
fi
# The real app, in the folder layout the Android Gradle plugin expects.
DST="$WORK/app/src/main"
rm -rf "$DST" && mkdir -p "$DST"
cp -r "$REPO/app/res" "$DST/res"
cp -r "$REPO/app/src" "$DST/java"
sed 's/ package="ru.negasni"//' "$REPO/app/AndroidManifest.xml" > "$DST/AndroidManifest.xml"
cd "$WORK" && "$GRADLE" --console=plain "$@"
