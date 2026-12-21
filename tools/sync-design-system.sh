#!/bin/sh
# Copies the Wero design system (Compose Multiplatform) into designsystem/upstream, replacing what is there.
# Usage: tools/sync-design-system.sh [--working-tree] [path to Prototype-AgenticDesignSystem/kmp/design-system]
# By default the last commit of the source is copied (not local edits); --working-tree copies the files as they are.
# Nothing in designsystem/upstream is edited by hand: our build settings are in designsystem/build.gradle.kts.
set -eu
WORKTREE=0
if [ "${1:-}" = "--working-tree" ]; then WORKTREE=1; shift; fi
SRC="${1:-$HOME/repos/Prototype-AgenticDesignSystem/kmp/design-system}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/designsystem/upstream"
[ -d "$SRC/src/commonMain" ] || { echo "No design system at $SRC" >&2; exit 1; }
rm -rf "$DEST"
mkdir -p "$DEST"
if [ "$WORKTREE" = 0 ] && git -C "$SRC" rev-parse --git-dir >/dev/null 2>&1; then
  PREFIX="$(git -C "$SRC" rev-parse --show-prefix)"
  git -C "$(git -C "$SRC" rev-parse --show-toplevel)" archive "HEAD:$PREFIX" src build.gradle.kts | tar -x -C "$DEST"
  VERSION="$(git -C "$SRC" rev-parse --short HEAD) (committed)"
else
  rsync -a --exclude '.DS_Store' "$SRC/src" "$SRC/build.gradle.kts" "$DEST/"
  VERSION="$(git -C "$SRC" rev-parse --short HEAD 2>/dev/null || echo unknown) (working tree)"
fi
mv "$DEST/build.gradle.kts" "$DEST/upstream.build.gradle.kts.txt"
printf 'source: %s\nversion: %s\ncopied: %s\n' "$SRC" "$VERSION" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > "$DEST/SOURCE.txt"
echo "Copied to $DEST"; cat "$DEST/SOURCE.txt"
