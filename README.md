# plate-scanner

[![CI](https://github.com/katre/plate-scanner/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/katre/plate-scanner/actions/workflows/ci.yml)

An Android app for personal use that photographs a license plate, reads it on
the phone, and shows that plate's New York City parking and camera violations.

See [DESIGN.md](DESIGN.md) for how it is designed.

## How it works

1. Point the camera at a plate or take a photo of it, pick an existing photo, or type the plate.
2. Confirm or correct the plate and state.
3. See the total violations, amount due, a breakdown by type, and each ticket.

The app needs Android 8.0 or later.

Plate recognition runs on the device and photos never leave it. Only the
confirmed plate and state are sent, to
[NYC Open Data](https://data.cityofnewyork.us/d/nc67-uf89).

The data covers tickets issued to a vehicle. It does not identify the owner or
who was driving.

### Enter an app token

Lookups work without an app token, but NYC Open Data then limits how many requests
come from the same network. A free token of your own avoids that:

1. Create an account on [NYC Open Data](https://data.cityofnewyork.us/), and sign in.
2. In your profile, open the developer settings and create an app token. If it asks
   for a name and description, anything will do. Socrata, which runs the website, has
   [more about app tokens](https://dev.socrata.com/docs/app-tokens).
3. Copy the app token. The app does not need the secret token, if there is one.
4. In the app, open the menu, tap **Admin**, and paste the token.
5. Tap **Test** to check it, and **Save**.

The token is stored encrypted on the phone, and sent only to NYC Open Data. Never
put it in the source code or a build file.

## Setup

Install [Bazelisk](https://github.com/bazelbuild/bazelisk) so that it runs as
`bazel`, and make sure `zip` and `unzip` are installed. Bazel downloads everything
else, including the JDK, a C++ toolchain and the Android SDK. You don't need
Android Studio or `ANDROID_HOME`.

### Accept the Android SDK license

Bazel only downloads the Android SDK after you accept its license. Without it, you
can't build the app, but you can still
[run the tests that don't need the SDK](#without-the-android-sdk).

1. Read the
   [Android SDK license agreement](https://developer.android.com/studio/terms).
2. If you accept it, create a file called `user.bazelrc` in the root of the
   repository, containing this line:

   ```
   common --repo_env=ACCEPTED_ANDROID_SDK_LICENSE_VERSION=37.0
   ```

`user.bazelrc` is local to you. Git ignores it, and it must never be committed.
If you haven't accepted the license, the download stops with a message that says
to edit `.bazelrc`. Use `user.bazelrc` instead, because `.bazelrc` is committed.

If the project moves to a new SDK version, read and accept the license again,
then update the version in that line.

## Building and testing

```sh
bazel test //...
bazel build //src/main/org/henchmonkey/platescanner/app
```

To install the app, turn on USB debugging on an Android phone, connect it, and run:

```sh
bazel mobile-install //src/main/org/henchmonkey/platescanner/app
```

This also allows the app to use the camera, so Android does not ask. To see the
question, take the permission away and open the app again:

```sh
adb shell pm revoke org.henchmonkey.platescanner android.permission.CAMERA
```

If you don't have `adb`, use the one that Bazel downloaded:
`$(bazel info output_base)/external/hermetic_android_toolchains++android+androidsdk_linux/platform-tools/linux/adb`.

### Release app

For everyday use, build the release app. It is about half the size. It is signed with
your own key, which stays outside this repository, so only you can update the app.

1. The first time, create the key. It asks for a new password:

   ```sh
   bazel run //tools/android/signing:create_key -- ~/keys/plate-scanner.keystore
   ```

   **Back up this file and its password**, and use them for every update. With another
   key, you have to uninstall the app before you can install it again, and then enter
   your app token again.
2. Build and sign the app. It asks for the password of the key:

   ```sh
   bazel run //tools/android/signing:sign_release -- ~/keys/plate-scanner.keystore ~/plate-scanner.apk
   ```

3. Install it on a connected phone:

   ```sh
   adb install -r ~/plate-scanner.apk
   ```

`bazel mobile-install` signs the app with a test key instead. To switch between the
two, uninstall the app first with `adb uninstall org.henchmonkey.platescanner`, and
then enter your app token again.

For each new release, raise `versionCode` and `versionName` in the app's
[`AndroidManifest.xml`](src/main/org/henchmonkey/platescanner/app/AndroidManifest.xml).

### Without the Android SDK

To run only the tests that don't need the Android SDK, such as those for `data`,
without downloading it or accepting its license:

```sh
bazel test --config=no-android-sdk //...
```

### Emulator tests

These tests open the app and take photos, and use Android Keystore and ML Kit, in an
Android emulator. `release_emulator_test` does this with the smaller release app.
`bazel test //...` skips them, so run them by name:

```sh
bazel test \
    //src/test/org/henchmonkey/platescanner/app:app_launch_emulator_test \
    //src/test/org/henchmonkey/platescanner/app:release_emulator_test \
    //src/test/org/henchmonkey/platescanner/ocr:ml_kit_emulator_test \
    //src/test/org/henchmonkey/platescanner/ocr/photos:plate_photos_emulator_test \
    //src/test/org/henchmonkey/platescanner/settings:keystore_emulator_test
```

The first run downloads about 1 GB, which takes about 4 GB on disk.

`plate_photos_emulator_test` also downloads about 10 MB of photos of real plates
from Wikimedia Commons. Their authors and licenses are in
[`photos.json`](src/test/org/henchmonkey/platescanner/ocr/photos/photos.json).
Add `--test_output=all` to see how each photo was read.

They need Linux on x86_64 with KVM: your user must be able to read and write
`/dev/kvm`. They also need some graphics libraries, which most desktops already
have. In a minimal Debian container, install them with:

```sh
apt-get install libx11-6 libx11-xcb1 libxext6 libxcb-shm0 libwayland-client0
```

### Maven artifacts

After changing the Maven artifacts in `MODULE.bazel`, update the lock file:

```sh
REPIN=1 bazel run @maven//:pin
```

## Continuous integration

GitHub Actions runs two jobs for every pull request and every push to `main`:

- `test` runs the tests that don't need the Android SDK.
- `android-test` builds the app and runs the tests that need the SDK, except the
  emulator test.

`android-test` fails unless the SDK license has been accepted for CI. To accept it,
read the [license](https://developer.android.com/studio/terms), then create a
repository variable called `ANDROID_SDK_LICENSE_VERSION` containing the SDK version,
`37.0`. It is under Settings → Secrets and variables → Actions → Variables. If the
project moves to a new SDK version, read and accept the license again, then update
the variable.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
