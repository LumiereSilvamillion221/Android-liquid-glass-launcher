#!/bin/bash
# Publishes files/dirs given as args into the orphan branch `ci-logs` (latest/<name> + run-N/<name>).
# Safe for concurrent jobs: each job only replaces its own entries and retries on push conflicts.
set -u
SRC=$(pwd); REPO_URL="https://github.com/${GITHUB_REPOSITORY}.git"
AUTH=$(printf 'x-access-token:%s' "$GH_TOKEN" | base64 -w0); RUN="run-${GITHUB_RUN_NUMBER:-0}"
for attempt in 1 2 3 4 5 6; do
  WORK=$(mktemp -d); cd "$WORK"; git init -q -b ci-logs; git remote add origin "$REPO_URL"
  if git -c http.extraheader="Authorization: Basic $AUTH" fetch -q --depth 1 origin ci-logs 2>/dev/null; then git reset -q --hard FETCH_HEAD; fi
  mkdir -p "$RUN" latest
  for f in "$@"; do
    [ -e "$SRC/$f" ] || continue
    n=$(basename "$f"); rm -rf "$RUN/$n" "latest/$n"; cp -r "$SRC/$f" "$RUN/$n"; cp -r "$SRC/$f" "latest/$n"
  done
  git add -A
  git -c user.name="ci" -c user.email="ci@users.noreply.github.com" commit -q -m "ci logs: $* (run ${GITHUB_RUN_NUMBER:-0}, ${GITHUB_SHA:-?})" || exit 0
  git -c http.extraheader="Authorization: Basic $AUTH" push -q origin HEAD:ci-logs && exit 0
  echo "push conflict, retry $attempt"; cd "$SRC"; sleep $((attempt * 3))
done
echo "log push failed"
