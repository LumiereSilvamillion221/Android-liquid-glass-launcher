#!/bin/bash
# Pushes files given as args into the orphan branch `ci-logs` (readable via raw.githubusercontent.com).
set -u
SRC=$(pwd)
REPO_URL="https://github.com/${GITHUB_REPOSITORY}.git"
AUTH=$(printf 'x-access-token:%s' "$GH_TOKEN" | base64 -w0)
WORK=$(mktemp -d); cd "$WORK"
git init -q -b ci-logs; git remote add origin "$REPO_URL"
if git -c http.extraheader="Authorization: Basic $AUTH" fetch -q --depth 1 origin ci-logs 2>/dev/null; then git reset -q --hard FETCH_HEAD; fi
RUN="run-${GITHUB_RUN_NUMBER:-0}"
mkdir -p "$RUN"
for f in "$@"; do [ -e "$SRC/$f" ] && cp -r "$SRC/$f" "$RUN/"; done
rm -rf latest && mkdir latest && cp -r "$RUN/." latest/
git add -A
git -c user.name="ci" -c user.email="ci@users.noreply.github.com" commit -q -m "ci logs for run ${GITHUB_RUN_NUMBER:-0} (${GITHUB_SHA:-?})" || exit 0
git -c http.extraheader="Authorization: Basic $AUTH" push -q origin HEAD:ci-logs || echo "log push failed"
