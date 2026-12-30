#!/bin/bash
# Signs the release app with a key from create_key. Use it with bazel run:
#   bazel run //tools/android/signing:sign_release -- KEY_FILE SIGNED_APK

set -euo pipefail

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

readonly apksigner="$PWD/$1"
readonly unsigned="$PWD/$2"
[[ $# == 4 ]] || fail "Give the path of the key file, and of the signed app to create."

# bazel run starts this in another directory than the user's.
cd "${BUILD_WORKING_DIRECTORY:-.}"
readonly key="$3"
readonly signed="$4"
[[ -f "$key" ]] || fail "$key does not exist. Create it with create_key."

# This replaces the signature of the test key that Bazel uses.
"$apksigner" sign --ks "$key" --ks-key-alias plate-scanner --v4-signing-enabled false \
  --in "$unsigned" --out "$signed"
"$apksigner" verify --print-certs "$signed"

echo "Created $signed. To install it: adb install -r $signed"
