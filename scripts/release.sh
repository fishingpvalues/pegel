#!/bin/bash
# Build signed Pegel APKs and publish them as a Forgejo release with the APKs attached.
#
#   scripts/release.sh 0.2.0 [notes-file]
#
# Needs: the release keystore at ~/.config/pegel/release.jks with its password in the macOS
# Keychain (service pegel-release-keystore, created by scripts/make-keystore.sh) and a Forgejo
# API token, taken from FORGEJO_TOKEN, else from the forgejo MCP server entry in ~/.claude.json,
# else read over SSH from /opt/potatostack/.env at run time. The token never touches disk or a
# command line here. FORGEJO and SSH_HOST can be overridden from the environment.
set -euo pipefail

VERSION="${1:?usage: scripts/release.sh <version> [notes-file]}"
NOTES_FILE="${2:-}"
TAG="v${VERSION}"
REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FORGEJO="${FORGEJO:-https://potatostack.tale-iwato.ts.net:3030}"
SSH_HOST="${SSH_HOST:-potatostack}"
OWNER_REPO="daniel/pegel"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
export JAVA_HOME

cd "$REPO_ROOT"
if [ -n "$(git status --porcelain)" ]; then
    echo "working tree not clean; commit first" >&2
    exit 1
fi

# versionCode: MAJOR*10000 + MINOR*100 + PATCH, monotonic for semver releases
IFS=. read -r MA MI PA <<< "${VERSION%%-*}"
CODE=$((MA * 10000 + MI * 100 + PA))

PEGEL_KEYSTORE="$HOME/.config/pegel/release.jks"
PEGEL_KEYSTORE_PASSWORD="$(security find-generic-password -a pegel -s pegel-release-keystore -w)"
export PEGEL_KEYSTORE PEGEL_KEYSTORE_PASSWORD

(cd android && ./gradlew --no-daemon -q clean ktlintCheck lintRelease testDebugUnitTest verifyRoborazziDebug \
    assembleRelease assembleDebug -Ppegel.versionName="$VERSION" -Ppegel.versionCode="$CODE")
unset PEGEL_KEYSTORE_PASSWORD

OUT="$REPO_ROOT/android/app/build/outputs/apk"
REL="$OUT/release/pegel-${VERSION}.apk"
DBG="$OUT/debug/pegel-${VERSION}-debug.apk"
cp "$OUT/release/app-release.apk" "$REL"
cp "$OUT/debug/app-debug.apk" "$DBG"
APKSIGNER="$(ls -d "$HOME"/Library/Android/sdk/build-tools/*/apksigner | sort -V | tail -1)"
"$APKSIGNER" verify --print-certs "$REL" | grep -m1 'SHA-256'
SUMS="$OUT/release/SHA256SUMS"
(cd "$OUT" && shasum -a 256 "release/$(basename "$REL")" "debug/$(basename "$DBG")" | sed 's#  [a-z]*/#  #') > "$SUMS"

git tag -a "$TAG" -m "Pegel $VERSION" 2>/dev/null || echo "tag $TAG exists, reusing"
git push -q origin "$TAG"
mkdir -p dist && cp "$REL" "$DBG" "$SUMS" dist/

TOKEN="${FORGEJO_TOKEN:-}"
if [ -z "$TOKEN" ] && [ -f "$HOME/.claude.json" ]; then
    TOKEN="$(python3 -c 'import json,os; print(json.load(open(os.path.expanduser("~/.claude.json")))["mcpServers"]["forgejo"]["env"]["FORGEJO_ACCESS_TOKEN"])' 2>/dev/null || true)"
fi
if [ -z "$TOKEN" ]; then
    TOKEN="$(ssh "$SSH_HOST" 'grep "^FORGEJO_API_TOKEN=" /opt/potatostack/.env | cut -d= -f2- | tr -d "\""')"
fi
# header via stdin config, so the token is not in the process list
api() { printf 'header = "Authorization: token %s"\n' "$TOKEN" | curl -sf -K - "$@"; }

BODY="Pegel $VERSION"
[ -n "$NOTES_FILE" ] && BODY="$(cat "$NOTES_FILE")"
EXISTING="$(api "$FORGEJO/api/v1/repos/$OWNER_REPO/releases/tags/$TAG" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])' 2>/dev/null || true)"
if [ -n "$EXISTING" ]; then
    RID="$EXISTING"
else
    RID="$(python3 -c 'import json,sys; print(json.dumps({"tag_name":sys.argv[1],"name":"Pegel "+sys.argv[2],"body":sys.argv[3]}))' "$TAG" "$VERSION" "$BODY" \
        | api -X POST -H 'Content-Type: application/json' -d @- "$FORGEJO/api/v1/repos/$OWNER_REPO/releases" \
        | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')"
fi
for f in "$REL" "$DBG" "$SUMS"; do
    api -X POST -F "attachment=@$f" "$FORGEJO/api/v1/repos/$OWNER_REPO/releases/$RID/assets?name=$(basename "$f")" > /dev/null
    echo "uploaded $(basename "$f")"
done
unset TOKEN
echo "$FORGEJO/$OWNER_REPO/releases/tag/$TAG"
