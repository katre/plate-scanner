#!/bin/bash
# Creates the key that signs the release app. Use it with bazel run:
#   bazel run //tools/android/signing:create_key -- KEY_FILE

set -euo pipefail

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

readonly keytool="$PWD/$1"
[[ $# == 2 ]] || fail "Give the path of the key file to create."

# bazel run starts this in another directory than the user's.
cd "${BUILD_WORKING_DIRECTORY:-.}"
key="$(realpath -m -- "$2")"
readonly key
readonly repository="$(realpath -m -- "${BUILD_WORKSPACE_DIRECTORY:?Use bazel run}")"

[[ "$key/" != "$repository"/* ]] ||
  fail "Keep the key outside the repository, so that it is never committed."
[[ ! -e "$key" ]] ||
  fail "$key already exists. If you lose a key, you can no longer update the app."

mkdir -p -- "$(dirname -- "$key")"
# Only the user may read the key.
umask 077
# Android wants keys to be valid for at least 25 years. This is about 27.
"$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -alias plate-scanner \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Plate Scanner"

echo "Created $key. Back up this file and its password: updates need the same key."
