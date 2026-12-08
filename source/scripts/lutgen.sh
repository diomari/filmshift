#!/usr/bin/env bash
# Generate the film-look .cube LUTs and their before/after previews.
#
#   scripts/lutgen.sh                 # every look in tools/lutgen/looks.py
#   scripts/lutgen.sh halide-warm     # just one
#   scripts/lutgen.sh --size 65       # finer grid
#   scripts/lutgen.sh --selftest      # verify the writer/sampler, no output
#
# Edit tools/lutgen/looks.py, rerun, open assets/lut-previews/_contact-sheet.jpg.
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

VENV="build/lutgen-venv"

if [ ! -x "$VENV/bin/python" ]; then
  log "Creating $VENV (one time)"
  python3 -m venv "$VENV"
  "$VENV/bin/pip" install --quiet --upgrade pip
  "$VENV/bin/pip" install --quiet pillow numpy
fi

"$VENV/bin/python" tools/lutgen/lutgen.py "$@"

# macOS only, and only for a full run — skip it when a single look was named.
if [ $# -eq 0 ] && command -v open >/dev/null 2>&1; then
  open assets/lut-previews/_contact-sheet.jpg 2>/dev/null || true
fi
