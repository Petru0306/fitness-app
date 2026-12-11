#!/usr/bin/env bash
# Puts the exercise library's photos in EXERCISE_MEDIA_DIR (default ~/fitness-app-data/exercise-media),
# where the backend serves them at /api/exercise-media/. Run once per server, and again only if the
# library migration moves to another dataset commit. Idempotent; the backend can keep running.
#
# free-exercise-db is public domain. Pinned to the commit V19 was generated from, so every path in
# the database has its file. ~100 MB download, ~110 MB on disk (frames + thumbnails).
set -euo pipefail

COMMIT=1932bd844ae839ec2d9bcdc95be43f49636ee0d4
SOURCE=free-exercise-db
MEDIA_DIR="${EXERCISE_MEDIA_DIR:-$HOME/fitness-app-data/exercise-media}"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# Work next to the target (same file system), so the final swap is a rename, not a copy.
mkdir -p "$MEDIA_DIR"
chmod 755 "$MEDIA_DIR"
work="$(mktemp -d "$MEDIA_DIR/.fetch.XXXXXX")"
trap 'rm -rf "$work"' EXIT

echo "Downloading $SOURCE@$COMMIT..."
curl -fsSL --retry 3 -o "$work/dataset.tar.gz" "https://codeload.github.com/yuhonas/free-exercise-db/tar.gz/$COMMIT"
mkdir "$work/src"
# Only the exercise photos (exercises/<id>/<n>.jpg), nothing else from the archive.
tar -xzf "$work/dataset.tar.gz" -C "$work/src" --strip-components=2 --wildcards "free-exercise-db-$COMMIT/exercises/*.jpg"

count="$(find "$work/src" -name '*.jpg' | wc -l)"
if [ "$count" -lt 1700 ]; then
  echo "Only $count photos in the archive, expected ~1750; aborting" >&2
  exit 1
fi
# Paths are served over HTTP: only the characters the dataset uses (checked, not assumed).
if find "$work/src" -mindepth 1 | sed "s|^$work/src/||" | grep -qv '^[A-Za-z0-9_-]*\(/[0-9]*\.jpg\)\?$'; then
  echo "Unexpected file name in the archive; aborting" >&2
  exit 1
fi

echo "Making thumbnails..."
java "$SCRIPT_DIR/Thumbnails.java" "$work/src"

# Swap the whole folder at once, so the backend never serves a half-copied set.
chmod 755 "$work/src"
find "$work/src" -type d -exec chmod 755 {} +
find "$work/src" -type f -exec chmod 644 {} +
rm -rf "$MEDIA_DIR/$SOURCE.old"
if [ -d "$MEDIA_DIR/$SOURCE" ]; then mv "$MEDIA_DIR/$SOURCE" "$MEDIA_DIR/$SOURCE.old"; fi
mv "$work/src" "$MEDIA_DIR/$SOURCE"
rm -rf "$MEDIA_DIR/$SOURCE.old"

echo "Done: $count photos in $MEDIA_DIR/$SOURCE ($(du -sh "$MEDIA_DIR/$SOURCE" | cut -f1))"
