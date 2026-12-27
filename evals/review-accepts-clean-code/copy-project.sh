#!/usr/bin/env bash
# Copies the project to review into the empty workspace of the run.
set -eu
cp -r "$(dirname "$0")/pricing" .
