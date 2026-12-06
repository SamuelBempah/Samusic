#!/usr/bin/env bash
# Ship an update to every installed Samusic: publishes the release APKs and a
# latest.json manifest to the repo's orphan `updates` branch. The app reads that
# manifest on launch (see AppUpdateChecker) and offers the new build in-app.
#
#   tools/publish_update.sh <version> [notes-file] [remote]
#
# Build first:  ./gradlew :app:assembleProdRelease
set -euo pipefail
VERSION="${1:?usage: publish_update.sh <version> [notes-file] [remote]}"
NOTES_FILE="${2:-}"
REMOTE="${3:-origin}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/app/build/outputs/apk/prod/release"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

python3 - "$VERSION" "$SRC" "$WORK" "${NOTES_FILE:-}" <<'PY'
import hashlib, json, os, shutil, sys
version, src, work, notes_file = sys.argv[1:5]
notes = open(notes_file).read() if notes_file else ""
apks = {}
for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
    path = os.path.join(src, f"app-prod-{abi}-release.apk")
    if not os.path.exists(path):
        continue
    name = f"Samusic-{version}-{abi}.apk"
    shutil.copy(path, os.path.join(work, name))
    data = open(path, "rb").read()
    apks[abi] = {"file": name, "sha256": hashlib.sha256(data).hexdigest(), "size": len(data)}
if not apks:
    sys.exit("no release APKs found - build assembleProdRelease first")
json.dump({"version": version, "notes": notes, "apks": apks}, open(os.path.join(work, "latest.json"), "w"), indent=2)
PY

# Keep the PC app's files that already live on the branch.
KEEP="$(mktemp -d)"
if git clone -q --depth 1 -b updates "$(git -C "$ROOT" remote get-url "$REMOTE")" "$KEEP" 2>/dev/null; then
  cp -f "$KEEP"/Samusic-Desktop-* "$KEEP"/desktop.json "$WORK"/ 2>/dev/null || true
fi
rm -rf "$KEEP"

cd "$WORK"
git init -q -b updates
git add -A
git -c user.name="Samusic Release" -c user.email="release@users.noreply.github.com" commit -q -m "Samusic $VERSION"
git remote add target "$(git -C "$ROOT" remote get-url "$REMOTE")"
git push -f target updates
echo "Published Samusic $VERSION to the updates branch."
