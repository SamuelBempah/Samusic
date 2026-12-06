#!/usr/bin/env bash
# Ship an update to every installed Samusic for PC: adds the desktop jars and a
# desktop.json manifest to the `updates` branch, keeping the phone app's files.
#
#   tools/publish_desktop.sh <version> [notes-file] [remote]
#
# Build first (once per OS):
#   ./gradlew :desktop:packageReleaseUberJarForCurrentOS -PtargetOs=win   # then copy the jar out
# Jars go in $JARS (default ../desktop-jars) named Samusic-win.jar / Samusic-linux.jar,
# and an optional installer as Samusic-win.msi.
set -euo pipefail
VERSION="${1:?usage: publish_desktop.sh <version> [notes-file] [remote]}"
NOTES_FILE="${2:-}"
REMOTE="${3:-origin}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JARS="${JARS:-$ROOT/../desktop-jars}"
URL="$(git -C "$ROOT" remote get-url "$REMOTE")"
BASE="https://raw.githubusercontent.com/$(echo "$URL" | sed -E 's#.*github.com[:/]##; s#\.git$##')/updates"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

git clone -q --depth 1 -b updates "$URL" "$WORK" 2>/dev/null || git init -q -b updates "$WORK"
cd "$WORK"
rm -rf .git Samusic-Desktop-*

python3 - "$VERSION" "$JARS" "$WORK" "$NOTES_FILE" "$BASE" <<'PY'
import hashlib, json, os, shutil, sys
version, jars, work, notes_file, base = sys.argv[1:6]
notes = open(notes_file).read() if notes_file else ""
out = {"version": version, "notes": notes}
for key, src, ext in (("jar", "Samusic-win.jar", "jar"), ("msi", "Samusic-win.msi", "msi")):
    p = os.path.join(jars, src)
    if os.path.exists(p):
        name = f"Samusic-Desktop-{version}-win.{ext}"
        shutil.copy(p, os.path.join(work, name))
        out[key] = {"url": f"{base}/{name}", "sha256": hashlib.sha256(open(p, "rb").read()).hexdigest()}
p = os.path.join(jars, "Samusic-linux.jar")
if os.path.exists(p):
    name = f"Samusic-Desktop-{version}-linux.jar"
    shutil.copy(p, os.path.join(work, name))
    out["linuxJar"] = {"url": f"{base}/{name}", "sha256": hashlib.sha256(open(p, "rb").read()).hexdigest()}
if "jar" not in out and "msi" not in out:
    sys.exit("no desktop build found in " + jars)
json.dump(out, open(os.path.join(work, "desktop.json"), "w"), indent=2)
PY

git init -q -b updates
git add -A
git -c user.name="Samusic Release" -c user.email="release@users.noreply.github.com" commit -q -m "Samusic for PC $VERSION"
git remote add target "$URL"
git push -f target updates
echo "Published Samusic for PC $VERSION to the updates branch."
