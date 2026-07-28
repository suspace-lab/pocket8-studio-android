#!/bin/sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/../.." && pwd)
OUTPUT_DIR="$REPO_DIR/build/ui-review/current"
BASELINE_DIR="$REPO_DIR/docs/ui/goldens/pixel10-portrait"
DEVICE=""
SKIP_BUILD=0
APPROVE=0

usage() {
  echo "Usage: $0 --device <serial> [--output <dir>] [--skip-build] [--approve]"
  echo "  --approve replaces the visual baseline after explicit human approval."
}

while [ "$#" -gt 0 ]; do
  case "$1" in
    --device) DEVICE=${2:-}; shift 2 ;;
    --output) OUTPUT_DIR=${2:-}; shift 2 ;;
    --skip-build) SKIP_BUILD=1; shift ;;
    --approve) APPROVE=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
  esac
done

if [ -z "$DEVICE" ]; then
  echo "A device serial is required. Run: adb devices" >&2
  exit 2
fi

command -v adb >/dev/null 2>&1 || { echo "adb is required" >&2; exit 1; }
command -v android >/dev/null 2>&1 || { echo "android CLI is required" >&2; exit 1; }

mkdir -p "$OUTPUT_DIR"

if [ "$SKIP_BUILD" -eq 0 ]; then
  "$REPO_DIR/gradlew" -p "$REPO_DIR" :app:assembleDebug
  adb -s "$DEVICE" install -r "$REPO_DIR/app/build/outputs/apk/debug/app-debug.apk"
fi

capture_screen() {
  screen=$1
  marker=$2
  layout_file="$OUTPUT_DIR/$screen-layout.json"

  echo "Capturing $screen"
  adb -s "$DEVICE" shell am force-stop com.pixtridge.studio
  adb -s "$DEVICE" shell am start -W -S --display 0 -n com.pixtridge.studio/.MainActivity \
    --es pixtridge.ui_review.screen "$screen" >/dev/null

  attempt=0
  ready=0
  while [ "$attempt" -lt 24 ]; do
    if android layout --device="$DEVICE" -o="$layout_file" >/dev/null 2>&1; then
      if grep -F "$marker" "$layout_file" >/dev/null 2>&1; then
        ready=1
        break
      fi
    fi
    attempt=$((attempt + 1))
    sleep 0.25
  done

  if [ "$ready" -ne 1 ]; then
    echo "Warning: $screen did not expose ready marker '$marker' before capture" >&2
  fi
  sleep 0.35
  android screen capture --device="$DEVICE" -o="$OUTPUT_DIR/$screen.png" >/dev/null
  android layout --device="$DEVICE" -o="$layout_file" >/dev/null
}

capture_screen projects "Search projects"
capture_screen code "Code editor, selected"
capture_screen sprite "Sprite editor, selected"
capture_screen map "Map editor, selected"
capture_screen sfx "Sound effect editor, selected"
capture_screen music "Music editor, selected"
capture_screen player "Pause game"

if [ "$APPROVE" -eq 1 ]; then
  mkdir -p "$BASELINE_DIR"
  for screen in projects code sprite map sfx music player; do
    cp "$OUTPUT_DIR/$screen.png" "$BASELINE_DIR/$screen.png"
    cp "$OUTPUT_DIR/$screen-layout.json" "$BASELINE_DIR/$screen-layout.json"
  done
  echo "Updated approved baseline: $BASELINE_DIR"
fi

REPORT_ARGS="--current $OUTPUT_DIR --output $REPO_DIR/build/ui-review/report --contracts $REPO_DIR/docs/ui/screens"
if [ -d "$BASELINE_DIR" ]; then
  REPORT_ARGS="$REPORT_ARGS --baseline $BASELINE_DIR"
fi
# shellcheck disable=SC2086
node "$SCRIPT_DIR/generate-report.mjs" $REPORT_ARGS
echo "UI review report: $REPO_DIR/build/ui-review/report/index.html"
