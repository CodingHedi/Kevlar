#!/usr/bin/env bash
# Copies the project into the empty workspace of the run.
set -eu
cp -r "$(dirname "$0")/shop" .
