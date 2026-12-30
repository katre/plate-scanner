#!/bin/bash
# Creates a key, and signs an app with it.

set -euo pipefail

readonly create_key="$1" sign_apk="$2" keytool="$3" apksigner="$4" app="$5"
readonly password="made-up-password"
export BUILD_WORKSPACE_DIRECTORY="$TEST_TMPDIR/repository"
export BUILD_WORKING_DIRECTORY="$TEST_TMPDIR/repository"
mkdir -p "$BUILD_WORKSPACE_DIRECTORY"

fail() {
  echo "FAILED: $*" >&2
  exit 1
}

# Without a terminal, the tools read passwords from the standard input.
create() { printf '%s\n%s\n' "$password" "$password" | "$create_key" "$keytool" "$1"; }

if create "keys/test.keystore"; then fail "Created a key in the repository."; fi
[[ ! -e "$BUILD_WORKSPACE_DIRECTORY/keys" ]] || fail "Left something in the repository."

create "../keys/test.keystore"
readonly key="$TEST_TMPDIR/keys/test.keystore"
[[ "$(stat -c %a "$key")" == 600 ]] || fail "Others can read the key."

before="$(sha256sum "$key")"
if create "../keys/test.keystore"; then fail "Replaced an existing key."; fi
[[ "$(sha256sum "$key")" == "$before" ]] || fail "Changed an existing key."

output="$(echo "$password" | "$sign_apk" "$apksigner" "$app" "$key" "../signed.apk")"
echo "$output"
[[ -f "$TEST_TMPDIR/signed.apk" ]] || fail "Did not create the signed app."
[[ "$(grep -c 'certificate DN:' <<<"$output")" == 1 ]] || fail "Not signed with one key."
grep -q 'certificate DN: CN=Plate Scanner' <<<"$output" || fail "Signed with another key."
