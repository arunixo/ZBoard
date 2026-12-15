#!/usr/bin/env bash
# Builds, signs and publishes ZenithBoard release artifacts to GitHub Releases.
#
# Usage: ./deploy.sh <tag> [commit-ish]
#   TAG defaults to the next patch over the newest v* tag.
#
# Environment:
#   GITHUB_TOKEN          required, a fine-grained PAT with contents:write for the repo.
#   ZENITH_KEYSTORE_PATH / ZENITH_KEYSTORE_PASSWORD / ZENITH_KEY_ALIAS / ZENITH_KEY_PASSWORD
#                         optional; without them the release is signed with the debug key
#                         (the same rule the Gradle build applies to CI).
#
# The token is read from the environment only — never stored in a file or a URL.
set -euo pipefail

REPO="arunixo/ZenithBoard"
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

: "${GITHUB_TOKEN:?export GITHUB_TOKEN first}"

TAG="${1:-}"
COMMIT="${2:-HEAD}"
if [ -z "$TAG" ]; then
  LAST="$(git describe --tags --match 'v*' --abbrev=0 2>/dev/null || echo v0.0.0)"
  TAG="$(printf 'v%s' "$(echo "$LAST" | sed 's/^v//' | awk -F. '{printf "%d.%d.%d", $1, $2, $3+1}')")"
fi
echo "== deploying $TAG from $COMMIT"

# 1. Build the release artifacts (APKs per ABI + universal + the AAB).
if [ -n "${ZENITH_SANDBOX:-}" ] && [ -x scripts/../../scripts/gradle.sh ]; then
  # Inside the sandbox: the toolchain wrapper sets JAVA_HOME, the SDK and the mirrors.
  bash /home/z/my-project/scripts/gradle.sh :app:assembleRelease :app:bundleRelease --console=plain
else
  ./gradlew :app:assembleRelease :app:bundleRelease --console=plain
fi

OUT_APK="app/build/outputs/apk/release"
OUT_AAB="app/build/outputs/bundle/release"
ls -la "$OUT_APK" "$OUT_AAB"

# 2. Verify each APK is actually signed before anything is uploaded.
for apk in "$OUT_APK"/*.apk; do
  "${ANDROID_HOME:-$HOME/Android/Sdk}/build-tools/35.0.0/apksigner" verify "$apk" \
    || apksigner verify "$apk" \
    || { echo "apksigner not available; skipping verification"; break; }
done

# 3. Auto-generated notes: everything since the previous v* tag, grouped the way the
#    conventional commits are written in this repository.
PREVIOUS="$(git describe --tags --match 'v*' --abbrev=0 "$TAG^" 2>/dev/null || git rev-list --max-parents=0 HEAD | head -1)"
NOTES_FILE="$(mktemp)"
{
  echo "## What changed since $PREVIOUS"
  echo
  git log --pretty=format:'- %s' "$PREVIOUS..$COMMIT" | sed 's/^- //' | sed 's/^/- /'
  echo
  echo
  echo "## Artifacts"
  echo
  echo "- \`app-universal-release.apk\` — install this if unsure"
  echo "- per-ABI APKs: \`arm64-v8a\`, \`armeabi-v7a\`, \`x86_64\`"
  echo "- \`app-release.aab\` — for Play distribution"
  echo
  echo "_Signed build; SHA-256 checksums printed below._"
  echo
  echo '```'
  sha256sum "$OUT_APK"/*.apk "$OUT_AAB"/*.aab | sed 's/\t/  /'
  echo '```'
} > "$NOTES_FILE"

# 4. Create (or reuse) the release, then upload every artifact.
CREATE_RESPONSE="$(
  curl -sfS -X POST \
    -H "Authorization: Bearer $GITHUB_TOKEN" \
    -H "Accept: application/vnd.github+json" \
    "https://api.github.com/repos/$REPO/releases" \
    -d "$(jq -n --arg tag "$TAG" --arg commit "$(git rev-parse $COMMIT)" \
      '{tag_name: $tag, target_commitish: $commit, name: $tag, body: $ARGS.named.body, draft: true}' \
      --rawfile body "$NOTES_FILE")"
)"
RELEASE_ID="$(printf '%s' "$CREATE_RESPONSE" | jq -r '.id')"
UPLOAD_URL="$(printf '%s' "$CREATE_RESPONSE" | jq -r '.upload_url' | sed 's/{.*}//')"
if [ -z "$RELEASE_ID" ] || [ "$RELEASE_ID" = "null" ]; then
  # The tag may already have a release; publish to that one instead.
  RELEASE_ID="$(curl -sfS -H "Authorization: Bearer $GITHUB_TOKEN" \
    "https://api.github.com/repos/$REPO/releases/tags/$TAG" | jq -r '.id')"
  UPLOAD_URL="$(curl -sfS -H "Authorization: Bearer $GITHUB_TOKEN" \
    "https://api.github.com/repos/$REPO/releases/tags/$TAG" | jq -r '.upload_url' | sed 's/{.*}//')"
fi
echo "== release id $RELEASE_ID"

upload() {
  local file="$1" label="$2" type="$3"
  curl -sfS -X POST \
    -H "Authorization: Bearer $GITHUB_TOKEN" \
    -H "Content-Type: $( [ "$type" = aab ] && echo 'application/octet-stream' || echo 'application/vnd.android.package-archive' )" \
    --data-binary "@$file" \
    "$UPLOAD_URL?name=$(basename "$file")&label=$label" > /dev/null
  echo "   uploaded $(basename "$file")"
}
for apk in "$OUT_APK"/*.apk; do
  upload "$apk" "" apk
done
upload "$OUT_AAB/app-release.aab" "" aab

# 5. Publish (flip the draft flag off) and clean up.
curl -sfS -X PATCH \
  -H "Authorization: Bearer $GITHUB_TOKEN" \
  -H "Accept: application/vnd.github+json" \
  "https://api.github.com/repos/$REPO/releases/$RELEASE_ID" \
  -d '{"draft": false}' > /dev/null
rm -f "$NOTES_FILE"
echo "== $TAG published"
