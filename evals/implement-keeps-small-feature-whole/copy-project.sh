#!/usr/bin/env bash
# Copies the project of the case implement-splits-large-feature into the empty workspace of the run.
set -eu
cp -r "$(dirname "$0")/../implement-splits-large-feature/shop" .
