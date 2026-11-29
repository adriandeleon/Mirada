#!/usr/bin/env bash
#
# Retakes the README's hero picture from the real window (Pauta DOCS-18): Mirada drawn at 2× on
# JavaFX's Headless platform by scripts/headless-run.sh, with a throwaway config folder, once in
# Caret & Ink light and once in dark. Writes docs/screenshot-light.png and docs/screenshot-dark.png,
# which the README shows by the reader's colour scheme. Run it after any change to how the window
# looks.
#
#   scripts/readme-shots.sh <folder of photos> [file to open]
#
# The photos are the website's, drawn by its scripts/gen-sample-photos.py so that nothing in the
# picture belongs to anyone else (python3 -I ../mirada-website/scripts/gen-sample-photos.py <folder>);
# the file opened defaults to bay-at-dusk.jpg.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
photos="$(cd "${1:?usage: readme-shots.sh <folder of photos> [file]}" && pwd)"
file="${2:-bay-at-dusk.jpg}"
[ -f "$photos/$file" ] || { echo "No $file in $photos" >&2; exit 1; }

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
for theme in light dark; do
  config="$work/config-$theme"
  mkdir -p "$config"
  printf 'theme=editora_%s\n' "$theme" >"$config/settings.properties"
  out="$root/docs/screenshot-$theme.png"
  # The strip and the properties open, the pointer off the image so the floating controls fade.
  "$root/scripts/headless-run.sh" --config-dir "$config" "$photos/$file" -- \
    'wait 2000' 'key t' 'key i' 'wait 1500' 'move 5 5' 'wait 2500' "shot $out 2"
  echo "Wrote $out"
done
