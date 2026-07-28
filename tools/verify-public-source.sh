#!/bin/sh
set -eu

repo_root=$(git rev-parse --show-toplevel)
cd "$repo_root"

current_paths=$(mktemp "${TMPDIR:-/tmp}/pixtridge-current-paths.XXXXXX")
history_paths=$(mktemp "${TMPDIR:-/tmp}/pixtridge-history-paths.XXXXXX")
trap 'rm -f "$current_paths" "$history_paths"' EXIT HUP INT TERM

git ls-files --cached --others --exclude-standard | sort -u > "$current_paths"
git log --all --name-only --pretty=format: | sed '/^$/d' | sort -u > "$history_paths"

forbidden_path_pattern='(^|/)(pico8(_emscripten)?\.(js|wasm|html)|formatted-runtime\.js)$|(^|/)(exports|artifacts)(/|$)|(^|/)public/runtime(/|$)|\.wasm$'

check_paths() {
    label=$1
    list=$2
    hits=$(grep -E "$forbidden_path_pattern" "$list" || true)
    if [ -n "$hits" ]; then
        printf '%s\n' "Forbidden official-runtime path found in $label:" >&2
        printf '%s\n' "$hits" >&2
        exit 1
    fi
}

check_paths "the working tree/index" "$current_paths"
check_paths "Git history" "$history_paths"

while IFS= read -r path; do
    case "$path" in
        *.js)
            [ -f "$path" ] || continue
            size=$(wc -c < "$path" | tr -d ' ')
            if [ "$size" -gt 700000 ] && [ "$path" != "app/src/main/assets/html-export/fake08-runtime.js" ]; then
                printf '%s\n' "Unexpected large JavaScript runtime candidate: $path ($size bytes)" >&2
                exit 1
            fi
            ;;
    esac
done < "$current_paths"

printf '%s\n' "Public-source provenance check passed: no forbidden official PICO-8 runtime path in the Android tree or its Git history."
