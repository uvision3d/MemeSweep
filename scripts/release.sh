#!/usr/bin/env bash
# Baut die Release-APK und veröffentlicht sie als GitHub-Release.
# Die App findet das Release über den Update-Check (releases/latest) und bietet es zum Installieren an.
#
# Nutzung: scripts/release.sh "Kurze Änderungsliste (Markdown)"
# Voraussetzung: versionCode/versionName in app/build.gradle.kts erhöht, gh CLI angemeldet.
set -euo pipefail
cd "$(dirname "$0")/.."

notes="${1:?Bitte Release-Notizen als erstes Argument angeben}"
version=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
tag="v$version"

if gh release view "$tag" >/dev/null 2>&1; then
    echo "Release $tag existiert schon – erst versionCode/versionName erhöhen." >&2
    exit 1
fi

./gradlew assembleRelease --no-daemon -q
apk="build/MemeSweep-$version.apk"
mkdir -p build
cp app/build/outputs/apk/release/app-release.apk "$apk"

gh release create "$tag" "$apk" --title "MemeSweep $version" --notes "$notes" --target "$(git rev-parse HEAD)"
echo "✅ $tag veröffentlicht"
