#!/bin/bash
# Commits a screenshot folder back to the branch that was built (CI only).
set -euo pipefail
DIR="$1"; MSG="$2"
git config user.name "github-actions[bot]"
git config user.email "41898099+github-actions[bot]@users.noreply.github.com"
git add "$DIR"
git diff --cached --quiet && { echo "No changes"; exit 0; }
git commit -m "$MSG [skip ci]"
for i in 1 2 3 4 5; do
  git pull --rebase origin "$GITHUB_REF_NAME" && git push origin "HEAD:$GITHUB_REF_NAME" && exit 0
  sleep $((i * 5))
done
exit 1
