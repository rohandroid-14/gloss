#!/bin/bash
# Builds and renders the four mock-ups in parallel.
cd "$(dirname "$0")"; T=$(mktemp -d); D=$(pwd -W)
one(){ python $1.py && "/c/Program Files/Google/Chrome/Application/chrome.exe" --headless=new --disable-gpu --hide-scrollbars --user-data-dir="$(cygpath -w $T/$1)" --window-size=1840,2110 --virtual-time-budget=8000 --screenshot="$D/../$2.png" "file:///$D/$1.html" >/dev/null 2>&1; }
one a A-pastel-editorial & one b B-playful-dots & one c C-geometric-reader & one d D-margin-notes & one final Gloss-approved & wait
ls -la ../*.png
