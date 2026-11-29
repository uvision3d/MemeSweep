#!/usr/bin/env bash
# Veröffentlicht die aktuelle Version: legt ein annotiertes Tag an und pusht es.
# Den Rest erledigt GitHub Actions (.github/workflows/release.yml): APK bauen + Release anlegen.
# Die App findet das Release dann über ihren Update-Check.
#
# Nutzung: scripts/release.sh "Kurze Änderungsliste (Markdown)"
# Voraussetzung: versionCode/versionName in app/build.gradle.kts erhöht und committet+gepusht.
set -euo pipefail
cd "$(dirname "$0")/.."

notes="${1:?Bitte Release-Notizen als erstes Argument angeben}"
version=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
tag="v$version"

if git ls-remote --exit-code --tags origin "refs/tags/$tag" >/dev/null 2>&1; then
    echo "Tag $tag existiert schon – erst versionCode/versionName erhöhen." >&2
    exit 1
fi
if [ -n "$(git status --porcelain)" ]; then
    echo "Es gibt uncommittete Änderungen – erst committen und pushen." >&2
    exit 1
fi

git tag -a "$tag" -m "$notes"
git push origin "$tag"
echo "✅ $tag gepusht – GitHub Actions baut jetzt die APK und legt das Release an."
