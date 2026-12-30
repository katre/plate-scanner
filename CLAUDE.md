# Plate Scanner

An Android app in Kotlin, built only with Bazel. Read `DESIGN.md` for the design,
the development workflow and progress, and `README.md` for setup.

## Commands

```sh
# Run all tests
bazel test //...
# Run only the tests that do not need the Android SDK or its license
bazel test --config=no-android-sdk //...
# Run the emulator tests, which the command above skips because they need KVM
bazel test \
    //src/test/org/henchmonkey/platescanner/app:app_launch_emulator_test \
    //src/test/org/henchmonkey/platescanner/app:release_emulator_test \
    //src/test/org/henchmonkey/platescanner/ocr:ml_kit_emulator_test \
    //src/test/org/henchmonkey/platescanner/ocr/photos:plate_photos_emulator_test \
    //src/test/org/henchmonkey/platescanner/settings:keystore_emulator_test
# Build the app
bazel build //src/main/org/henchmonkey/platescanner/app
# Build the smaller release app
bazel build //src/main/org/henchmonkey/platescanner/app:release
# Install the app on a connected phone
bazel mobile-install //src/main/org/henchmonkey/platescanner/app
# Update the lock file after changing artifacts
REPIN=1 bazel run @maven//:pin
```

Code is in `src/main/org/henchmonkey/platescanner/`, with one Bazel package per
directory. Tests are in the matching package under `src/test`. Android manifests
and resources are in the same package as the code that uses them.

Do not add Gradle files. Bazel downloads the Android SDK, the JDK and the C++
toolchain, so do not install them or rely on `ANDROID_HOME`.

## Rules

- **License.** Only the developer can accept the Android SDK license. Give them
  the link in `README.md` and wait for a yes before creating `user.bazelrc` with
  the acceptance line. Never put that line in `.bazelrc`, and never commit
  `user.bazelrc`. The same goes for the repository variable
  `ANDROID_SDK_LICENSE_VERSION`, which accepts it for CI: only the developer sets
  it. Ask again if the SDK version changes.
- **Commits.** Every commit's author and committer is the developer, a human:
  John Cater, with the email address in the configured git identity. Check that
  identity before committing. Never commit as Claude or add a `Co-Authored-By`
  line for a model. When a model helped, end the message with an `Assisted-By`
  line naming the exact model, for example `Assisted-By: Claude Opus 5.5`.
- **Pull requests.** Use the `github-pr-steps` skill, with one small step per
  pull request, on a branch named `claude/ms-N-S-short-name` (milestone N, step
  S). Tick the step under Progress in `DESIGN.md` in the same pull request, and
  the milestone in its last one. Never push to `main`, and never approve or
  merge; that is the developer's to do. Do not start the next step until the
  developer has merged.
- **Secrets.** Never commit an app token, a signing key, or photos of real
  plates. The token is entered only on the Admin screen; do not add a build-time
  setting for it. Use made-up plates and tokens in tests and fixtures. The only
  exception is `src/test/org/henchmonkey/platescanner/ocr/photos/photos.json`,
  which lists plates in photos already published on Wikimedia Commons. Never
  commit the photos themselves, and never look those plates up.
