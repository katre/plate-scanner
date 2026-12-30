# Plate lookup Android app: design doc

Dec 21, 2026 · @katre

## Summary

The app photographs a license plate, reads it on the phone, and shows that plate’s New York City parking and camera violations. It is for personal use, builds with Bazel, and queries NYC Open Data directly with no server. The user enters their own Socrata app token on an Admin screen.

**Goals**

- Go from opening the app to seeing results in three taps: capture, confirm, look up.
- Let the user correct the plate and state before any lookup.
- Show totals, amount due, a breakdown by violation type, and each ticket.
- Work from the camera, an existing photo, or typed entry.

**Out of scope for version 1**

- Identifying a vehicle’s owner or driver. The data does not contain either.
- Continuous or bulk plate scanning (the app can read the preview by itself, but stops at the first plate, for the user to confirm), location logging, and alerts about a plate.
- Cities other than New York.
- Paying or disputing tickets, or filing 311 reports.

## User flow

1. **Capture.** The app opens on a camera preview with a plate-shaped guide box. Pinching zooms the camera, so that the plate can fill the box. When the app is certain of a plate in the box, it opens the next screen without waiting for the shutter. A checkbox turns this off, and the app remembers it. Buttons: shutter, torch, zoom (1×, 2× and 4×), pick a photo, type a plate.
2. **Confirm.** The cropped plate image sits above an editable plate field and a state picker. Other readings appear as tappable chips. Nothing is sent until the user taps Look up.
3. **Results.** A summary card comes first, then a breakdown by violation type, then tickets with the newest first.
4. **Ticket detail.** Tapping a ticket shows every available field and a link to the summons image when there is one.

**Results summary card**

- Plate and state as searched, with an Edit button
- Total violations and total amount due
- How many tickets the total leaves out because they have no amount, if any
- School-zone speed camera tickets: all time and last 12 months
- Red light camera tickets: all time and last 12 months
- Date and time of the lookup

A menu item opens [How’s My Driving NY](https://howsmydrivingny.nyc/) in the browser for comparison.

Until milestone 5 adds the camera, the app opens on the Confirm screen, with an empty plate and New York selected. A button there picks a photo. The picker forgets the user’s search each time and cannot restore it, so on Android 16 (version 36.1) and later the app asks it to show results for “license plate” first.

The same menu, available from the capture, confirm and results screens, opens the Admin screen. Lookups work before a token is saved, so Admin is never a required first step.

## Data sources

Version 1 uses one dataset, Open Parking and Camera Violations (`nc67-uf89`). It carries both violation details and current payment status.

| Dataset | ID | Updated | Use |
| --- | --- | --- | --- |
| [Open Parking and Camera Violations](https://data.cityofnewyork.us/api/views/nc67-uf89) | `nc67-uf89` | New violations weekly on Sundays; status changes daily, Tuesday to Sunday | Version 1 |
| [Parking Violations Issued, FY 2027](https://data.cityofnewyork.us/api/views/pvqr-7yc4) | `pvqr-7yc4` | Monthly | Later: street location, vehicle make and color |
| [Parking Violations Issued, FY 2026](https://catalog.data.gov/dataset/parking-violations-issued-fiscal-year-2026) | `9mwx-gamw` | Snapshot at time of issue | Later: same |

The fiscal-year datasets name the plate columns `plate_id` and `registration_state`, not `plate` and `state`. The ID `pvqr-7yc4` appears to be reused for each new fiscal year, so later work must check the dataset’s title rather than hard-code a year.

### Request

```
GET https://data.cityofnewyork.us/resource/nc67-uf89.json
    ?$where=plate='ABC1234' AND state='NY'
    &$order=summons_number
    &$limit=1000
    &$offset=0
X-App-Token: <token>
```

- URL-encode every parameter. Allow only `A-Z0-9` in the plate and a fixed list of state codes, so user text can never alter the query.
- If a page returns exactly 1,000 rows, request the next offset. Drop tickets that appear on two pages, which can happen if the dataset changes in between.
- Do not filter on `license_type`; show it instead. One plate number can exist under several plate types.
- Use the SODA 2.1 endpoint above. [Socrata says it remains supported](https://support.socrata.com/hc/en-us/articles/34730618169623-SODA3-API) alongside SODA3.

### Fields

| Field | Format | Handling |
| --- | --- | --- |
| `plate`, `state`, `license_type` | Text | Example type: `PAS`. Look up plates of up to 10 characters. States include Canadian provinces and codes such as `DP` |
| `summons_number` | Number sent as a string | Unique key; keep as a string |
| `issue_date` | Text, `MM/DD/YYYY` | Parse and sort in the app; server sorting would be alphabetical |
| `violation_time` | Text, such as `02:32A` | `A` or `P` suffix; midnight is `12:00A` or `00:00A`. Show the raw text if parsing fails, as for `23:00P` |
| `violation` | Text | May be missing; group as Unknown |
| `fine_amount`, `penalty_amount`, `interest_amount`, `reduction_amount`, `payment_amount`, `amount_due` | Decimal strings | Parse to `BigDecimal`; may be missing |
| `judgment_entry_date` | Text, `MM/DD/YYYY` | Optional |
| `violation_status` | Text | Optional; for example, a hearing outcome |
| `precinct`, `county`, `issuing_agency` | Text | County has 50 different values, such as `QN` and `Bronx`; map the clear ones to boroughs, and show the others as they are |
| `summons_image` | Object with `url` and `description` | Optional. The links use HTTP; change them to HTTPS. Images are unavailable Sundays 5:00 to 10:00 am |

Treat every field except `summons_number` as nullable. About 4% of rows have only the plate, state, license type, summons number, issue date and image. Match camera categories against real values, not guessed strings: `CameraCategory` has the names of the school-zone speed, red light, bus lane and MTA bus cameras, from a list of all 108 names in the dataset.

### App token

The user pastes a free Socrata app token into the Admin screen, and the app stores it encrypted on the phone. No token appears in the source, build files, or APK. [Socrata’s token guide](https://dev.socrata.com/docs/app-tokens) says requests without a token share a much lower limit based on IP address, and throttled requests return HTTP 429.

**Admin screen**

- Status: “No token saved” or “Token saved, ending in” and the last four characters, which are left out for a token shorter than 12
- A masked token field with a show/hide button; trim whitespace on save, and refuse characters that cannot be sent. What is typed is kept only in memory, not in Android’s saved screen state.
- Save, Test, and Remove buttons; Remove asks for confirmation
- A link to Socrata’s instructions for creating a token

Test checks the token in the field, or the saved one if the field is empty. It requests one row from the dataset with the token and reports success, a rejected token, or a network problem. It sends no plate. Saving does not require a passing test, so a token can be entered offline.

The screen has no separate password; the phone’s lock screen protects it.

**Storage and use**

- Encrypt with an AES-GCM key generated in Android Keystore, and keep only the ciphertext and IV in Preferences DataStore. Do not use `EncryptedSharedPreferences`, which [Android has deprecated](https://developer.android.com/reference/androidx/security/crypto/package-summary).
- Put storage behind a `TokenStore` interface so tests can use a fake.
- An OkHttp network interceptor reads the current token for each request, so changes apply without a restart. It adds `X-App-Token` only for `data.cityofnewyork.us`, even after a redirect, and omits the header when no token is saved.
- A token with characters that cannot be sent, such as spaces, counts as rejected. OkHttp’s own error for this would include the token.
- Create a new key for each token, which also replaces a key that has stopped working. Delete the key when the token is removed.
- If decryption fails, clear the stored value, continue without a token, and ask the user to enter it again. Remember that this happened until a token is saved or removed, so that a restart does not hide it.
- Never log the token or include it in error messages.

## Architecture

The app is written in Kotlin and built and tested only with Bazel; there are no Gradle files. Bazel downloads the Android SDK, the JDK, and a C++ toolchain, so a developer machine needs only Bazelisk, `zip`, and `unzip`. Plate parsing and ticket logic live in plain JVM targets, so their tests need no Android dependencies.

The display name is **Plate Scanner**. The Kotlin package and Android application ID are `org.henchmonkey.platescanner`.

| Concern | Choice |
| --- | --- |
| Build | Bazel with Bzlmod, `rules_android`, `rules_kotlin` |
| Maven dependencies | `rules_jvm_external` with a committed lock file |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| State | One ViewModel per screen exposing `StateFlow`; the capture screen uses `PlateCamera` instead |
| Camera | CameraX preview, still capture and image analysis; `camera-compose` shows the preview |
| Photo import | Android photo picker, which needs no storage permission |
| Text recognition | ML Kit bundled Latin model, `com.google.mlkit:text-recognition:16.0.1` |
| Network | Retrofit, OkHttp, kotlinx.serialization |
| Token storage | Android Keystore and Preferences DataStore |
| Dependency wiring | Manual, through one `AppContainer` |
| Minimum Android version | Android 8.0 (API 26) |
| Tests | `kt_jvm_test`; `kt_android_local_test` with Robolectric for Compose UI |

The bundled model adds [about 4 MB per architecture](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) and works without a first-run download. Use current stable versions of the other libraries.

```
MODULE.bazel  MODULE.bazel.lock  maven_install.json
.bazelversion  .bazelrc  .gitignore
user.bazelrc    SDK license acceptance; local only, never committed
BUILD.bazel     Kotlin toolchain and compiler plugins
tools/          Rules and downloads for emulator and Robolectric tests; commands to sign the app
toolchains/     Placeholder C++ toolchain for Android
third_party/    Patches for Bazel modules
.github/        Continuous integration

src/main/org/henchmonkey/platescanner/
app/            android_binary, MainActivity, PlateScannerApp (navigation), WaitForPlate, PickPlatePhoto, AppContainer
ui/capture/     CaptureScreen, CameraPermission, FramedArea, PlateCamera (interface), CameraXPlateCamera
ui/confirm/     ConfirmScreen, CropScreen, ConfirmViewModel, PlatePhoto
ui/frame/       PlateFrame, shared by the capture and crop screens
ui/accessibility/  ScreenTitle, and what screen readers say; shared by every screen
ui/results/     ResultsScreen, TicketDetailScreen, ResultsViewModel
ui/menu/        AppMenu, shared by the capture, confirm and results screens; BackButton
ui/admin/       AdminScreen, AdminViewModel
ocr/            PlateRecognizer (interface), MlKitPlateRecognizer, RecognitionException, loadPhoto
settings/       TokenStore (interface), KeystoreTokenStore, KeystoreTokenCipher,
                CaptureSettings (interface), DataStoreCaptureSettings
domain/         RecognizedText, PlateCandidateParser, PlateWatcher, PlateQuery, PlateState, Violation, ViolationSummary
data/           ViolationsApi, ViolationDto, ViolationsRepository, LookupResult

src/test/org/henchmonkey/platescanner/
                Tests, in the same directories as the code they test
```

Directories match the Kotlin package names. Each directory is one Bazel package: libraries are under `src/main`, and their tests are in the matching package under `src/test`. Android manifests and resources (`res/`) are in the same package as the code that uses them. `domain` and `data` use `kt_jvm_library`; `ui/*`, `ocr`, and `settings` use `kt_android_library`. Keep visibility narrow: `domain` depends on nothing else in the app, and only `app` depends on the UI packages.

### Bazel setup

Start from these versions. The modules are the newest stable releases in the [Bazel Central Registry](https://registry.bazel.build/) as of December 21, 2026. Milestone 1 builds them together. The files in the repository are the reference; the snippets below are where they started, and the notes after them explain the differences.

| Component | Version |
| --- | --- |
| Bazel | 9.4.0 (`rules_android` needs 8.6.0 or later) |
| `rules_android` | 0.8.3 |
| `rules_kotlin` | 2.5.0 |
| `rules_jvm_external` | 7.3 |
| `rules_robolectric` | 4.18.1 |
| `rules_shell` | 0.8.0 |
| `rules_python` | 1.8.0 |
| `hermetic_android_toolchains` | 0.6.0 |
| `llvm` | 0.8.28 |
| `protobuf` | 33.4 |
| `rules_go` and Go | 0.65.0 and 1.26.12 |
| Android SDK and build tools | 37.0 and 37.0.0 |

```python
# MODULE.bazel (starting point)
module(name = "plate_scanner")

bazel_dep(name = "llvm", version = "0.8.28")
bazel_dep(name = "platforms", version = "1.0.0")
bazel_dep(name = "rules_android", version = "0.8.3")
bazel_dep(name = "rules_kotlin", version = "2.5.0")
bazel_dep(name = "rules_jvm_external", version = "7.3")
bazel_dep(name = "rules_robolectric", version = "4.18.1", repo_name = "robolectric")
bazel_dep(name = "hermetic_android_toolchains", version = "0.6.0")

# Download a C++ toolchain instead of using an installed compiler.
register_toolchains("@llvm//toolchain:all")

android_tools = use_extension(
    "@rules_android//bzlmod_extensions:android_extensions.bzl",
    "remote_android_tools_extensions",
)
use_repo(android_tools, "android_tools")

# Download a pinned Android SDK instead of using an installed one.
android = use_extension("@hermetic_android_toolchains//:extensions.bzl", "android")
android.sdk(
    build_tools_version = "37.0.0",
    version = "37.0",
)
use_repo(android, "androidsdk")

# Make the @androidsdk labels inside rules_android use the same SDK.
rules_android_sdk = use_extension(
    "@rules_android//rules/android_sdk_repository:rule.bzl",
    "android_sdk_repository_extension",
)
override_repo(rules_android_sdk, "androidsdk")

register_toolchains("@androidsdk//:all")

maven = use_extension("@rules_jvm_external//:extensions.bzl", "maven")
maven.install(
    aar_import_bzl_label = "@rules_android//rules:rules.bzl",
    artifacts = [
        # Compose, CameraX, ML Kit, Retrofit, DataStore, test libraries
    ],
    lock_file = "//:maven_install.json",
    repositories = [
        "https://maven.google.com",
        "https://repo1.maven.org/maven2",
    ],
    use_starlark_android_rules = True,
)
use_repo(maven, "maven")
```

```
# .bazelrc (starting point)
common --java_language_version=17
common --java_runtime_version=remotejdk_17
common --tool_java_language_version=17
common --tool_java_runtime_version=remotejdk_17

# Local settings, including Android SDK license acceptance. Keep this last.
try-import %workspace%/user.bazelrc
```

```
# user.bazelrc (created by each developer, never committed)
# Add only after reading and accepting the Android SDK license.
common --repo_env=ACCEPTED_ANDROID_SDK_LICENSE_VERSION=37.0
```

```
# .gitignore
/bazel-*
/user.bazelrc
```

- **C++ toolchain.** The app has no C++ code, but Bazel’s Java rules need a C++ toolchain. The [llvm module](https://registry.bazel.build/modules/llvm) downloads one, so no compiler has to be installed. For Android, `android_binary` requires a toolchain but only uses it to link C++ code, so `//toolchains/android_cc` is a placeholder with no tools. Prebuilt libraries, such as ML Kit’s, are copied without linking.
- **Go.** `rules_android` builds some of its tools with Go, but asks for a version that is too old for the libraries it ends up with. `MODULE.bazel` selects a newer one.
- **Protocol buffers.** `.bazelrc` selects the prebuilt compiler, because compiling it takes several minutes.
- **`zip` and `unzip`.** `rules_android` runs these from the system, so they must be installed.
- **Downloads.** Maven Central sometimes refuses downloads with “429 Too Many Requests”, mostly in CI. `tools/bazel_downloader.cfg` makes Bazel fall back to Google’s copy of it. Checksums make sure that both provide the same files. The many “404 Not Found” warnings from `maven.google.com` are harmless: Bazel tries it first for every library.
- **Compiler plugins.** Define a `kt_compiler_plugin` for Compose and one for kotlinx.serialization. The Compose plugin artifact, `kotlin-compose-compiler-plugin-embeddable`, must match the Kotlin compiler version that `rules_kotlin` provides.
- **Maven dependencies.** The app’s libraries have their own list, named `app_maven` but still used as `@maven`. In the default list, the Bazel rules add their own libraries, which replaced one that Compose needs with an empty placeholder and crashed the app. The placeholder, `listenablefuture`, is for apps that use Guava, which has its own copy of the class. The app now has Guava, because `camera-compose` needs it for tapping to focus. If Guava is ever removed from the app, Robolectric still brings in the placeholder, so `MODULE.bazel` must then force the real version, 1.0.
- **AndroidX versions.** Libraries in one AndroidX family, such as `androidx.lifecycle`, only work with matching versions. When libraries ask for a mix, `bazel run @maven//:pin` fails with “Conflicting dependencies”. Fix it by listing the outdated library in `MODULE.bazel` at the newer version.
- **OkHttp.** Use version 4.12.0, which Retrofit 3.0.0 is built on. OkHttp 5 has separate libraries for Android and the JVM, but `data` is tested on the JVM and used on Android, so it needs one library for both.
- **Reference.** Follow the [rules\_kotlin Compose example](https://pigweed.googlesource.com/third_party/github/bazelbuild/rules_kotlin/+/HEAD/examples/jetpack_compose/) for the toolchain, plugin, and `.bazelrc` settings. It uses JDK 17 and D8 dexing flags; keep only flags the pinned versions still need.
- **Android rules.** Load `kt_android_library` and `kt_android_local_test` from `@rules_kotlin//kotlin:android.bzl`, and `android_binary` from `@rules_android//rules:rules.bzl`.
- **Android SDK.** [hermetic\_android\_toolchains](https://github.com/keith/hermetic_android_toolchains) downloads a pinned SDK with checksums. The build must not read `ANDROID_HOME`. Its module extension fails unless it is used with `dev_dependency = True`. Omit the NDK, because the app has no native code of its own.
- **SDK license.** Each developer reads and accepts the license, then records it in their own `user.bazelrc`. That file is in `.gitignore`, and `ACCEPTED_ANDROID_SDK_LICENSE_VERSION` must never be set in a committed bazelrc file. Because `.bazelrc` uses `try-import`, a missing `user.bazelrc` is not itself an error; the SDK download stops with a message about the license. That message says to edit `.bazelrc`, so the README must direct people to `user.bazelrc` instead. Changing the SDK version means accepting again and updating the line. CI reads the accepted version from a repository variable, `ANDROID_SDK_LICENSE_VERSION`, which only the developer sets.
- **Tests without the SDK.** `bazel test --config=no-android-sdk //...` runs only the tests that don’t need the SDK, without accepting its license. Leaving out the other tests is not enough: `rules_android` registers the SDK’s toolchains, so Bazel downloads the SDK even for a plain Kotlin test. The config therefore replaces it with the empty repository in `//tools/android/no_sdk`. `robolectric_test` and `emulator_test` add the `requires-android-sdk` tag that the config leaves out. Add that tag to any other test that needs the SDK; without it, the test fails under this config.
- **adb.** Point `mobile-install` at the downloaded `adb` with `--adb`, using one `.bazelrc` line per operating system. From this repository, the paths start with `external/hermetic_android_toolchains++android+androidsdk_`, not the prefix shown in the module’s README. `mobile-install` also grants every permission, so Android never asks for the camera; `README.md` says how to see the question. `mobile-install` needs the app’s full label: through an alias, Bazel looks for the launcher in the wrong directory. `rules_android` 0.8.3 also fails to install with a relative `--adb` path, so `third_party/rules_android` has a patch that makes it absolute. A [proposed change](https://github.com/bazelbuild/rules_android/pull/525) would use the SDK’s `adb` automatically, but may not fix relative paths. Once it is released, test `mobile-install` without the patch before removing it.
- **Platforms.** Build `arm64-v8a` for the phone and `x86_64` for the emulator, using the platforms in `rules_android`. `mobile-install` puts native libraries in a directory named after the platform, so a platform with any other name fails to install with `INSTALL_FAILED_NO_MATCHING_ABIS`.
- **Robolectric.** Keep the Robolectric Maven version the same as `rules_robolectric`’s. Write tests with `robolectric_test` from `//tools/robolectric:robolectric_test.bzl`, not `kt_android_local_test`, which downloads 14 versions of Android, up to 250 MB each. Tests run on Android 15 only, because later versions need a newer JDK than 17.
- **R8 and D8.** These turn classes into Android’s format, and come in one download. `rules_android` 0.8.3 uses version 9.3.16, which cannot read the metadata of Kotlin 2.5 and printed thousands of warnings, so `MODULE.bazel` replaces it with 9.5.39. When `rules_android` changes its version, Bazel fails because the repository to replace is gone. Remove the replacement if the new version is 9.5 or later. After updating Kotlin, check that `mobile-install` does not print “malformed kotlin.metadata”.
- **Remaining warnings.** `mobile-install` prints about 20 warnings about libraries, such as Guava, OkHttp and AndroidX. They are harmless: a type that “was not found” is optional, or in another library that the app includes. “Only supported starting with Android O” appears because `mobile-install` ignores that the app needs Android 8 (O). The “invalid locals information” in `viewpager` only affects debugging.
- **Release app.** `//src/main/org/henchmonkey/platescanner/app:release` is the same app after R8 has removed the code and resources it does not need, which halves its size to about 15 MB. Keep using the normal target for `mobile-install`.
  - Libraries say which of their code to keep. `.bazelrc` has two `--define` flags that make `rules_android` read all of these rules, which it does not do by default.
  - `release.pro` keeps the names of classes and methods, so that crash logs are readable. This adds only 0.1 MB.
  - The target is tagged `manual`, because R8 takes over a minute. `release_emulator_test` builds and checks it, so run that before opening a pull request.
  - R8 prints hundreds of messages that a type is “defined by both” the program and a library. They are harmless, because these are copies of the same class.
- **Signing.** Bazel signs both apps with a test key that everyone has. `bazel run //tools/android/signing:sign_release` replaces that signature with the developer’s own key, and asks for its password in the terminal. The key is not a build input, so neither Bazel nor its caches ever have it. `create_key` makes the key with the JDK that Bazel downloads, and refuses to put it in the repository or to replace one. `signing_test` runs both with a key it throws away.
- **Emulator tests.** `//tools/android:emulator_test.bzl` starts an Android 11 emulator, installs the app, and runs an instrumentation. One test uses the app as a person would: it opens with the camera on, is still running 10 seconds later, has read the preview, zooms, takes photos and reads them, saves a token, and says that it is offline. It runs in its own process and sees only the screen, so `release_emulator_test` does the same with the release app. The emulator’s camera shows a made-up scene without a plate. Another saves a token with the real Android Keystore, which Robolectric does not have. A third loads photos, and reads a drawing of a made-up plate with ML Kit. A fourth reads real plates; see Recognition target. They need KVM, so they are tagged `manual` and `bazel test //...` skips them. The rule is our own because `rules_android` [does not have one yet](https://github.com/bazelbuild/rules_android/issues/102). The emulator and system image have their own repositories, defined in `//tools/android:repositories.bzl`, so Bazel downloads them only to run these tests. They take about 1 GB to download and 4 GB on disk, and use the same license as the SDK. Still check camera, Keystore, and ML Kit behavior on a real phone, because neither Robolectric nor the emulator runs them faithfully.

```
bazel build //src/main/org/henchmonkey/platescanner/app
bazel test //...
bazel mobile-install //src/main/org/henchmonkey/platescanner/app
```

### Plate recognition

ML Kit reads general text, not plates specifically, so the app ranks candidates and the user confirms one.

1. Correct image rotation and crop to the guide box plus a 15% margin on each side. Keep the whole photo, so that the user can still crop it to a plate that was outside the box. The preview and the photo both have a 4:3 shape, so that the box is in the same place in both. Zooming uses the camera’s own zoom, which changes both in the same way. The zoom stays the same for the next photo. Imported photos use the full image. If the plate is not found, or is misread, the user can crop the photo by hand: they move and zoom it behind a frame shaped like a plate, and the app reads only that part. They are shrunk to at most 3072 pixels on the longer side, to limit the memory they need.
2. Run recognition. ML Kit wants characters at least 16 × 16 pixels, so capture at up to 3072 × 2304.
3. For each line, uppercase it and remove everything except letters and digits. Also try joining adjacent elements, because NY plates are often split at the center. The halves may even be read as separate lines, so join lines that are side by side.
4. Keep strings of 2 to 8 characters. Drop state names, slogans, and dealer-frame text. Ignore a whole line that has a car brand, another word dealers use, a phone number or a web address.
5. Rank by plate pattern, then text height, then closeness to the center. Strong patterns are `AAA9999` (NY passenger) and `T999999C` (NYC taxi and for-hire).
6. Prefill the best candidate and offer up to three others.
7. Preselect a state only if its name was read; otherwise select NY.

**Reading the preview.** While the preview is showing, the app also reads frames from the camera, so that the user does not have to tap the shutter.

- Frames are 1280 × 960 if the camera has that size, or about that; the emulator’s are 640 × 480. They are cropped like a photo. The app reads one at a time, with a pause of 0.1 seconds in between, and skips the frames that arrive meanwhile.
- `PlateWatcher` accepts a plate if it matches a strong pattern as it was read, and three frames in a row agree. Other plates need the shutter, because nothing shows that they were read correctly. Of the 31 published photos, 10 match a strong pattern, and 9 of those are right. The other is a Vermont plate with an extra character, which several frames can agree on, so the user still confirms every plate.
- The frame that was accepted becomes the photo on the confirm screen. It is smaller than a photo from the shutter, but it is known to be readable.
- The app does not accept the plate that the user last saw on the confirm screen. Otherwise, Retake would open that screen again straight away. The shutter still works for that plate.
- `CaptureSettings` remembers the checkbox, in a file of its own.
- Only the first frame’s size and time are logged.

For commonly confused characters (O/0, I/1, B/8, S/5, Z/2), offer alternatives as chips. Never swap characters silently. If swapping makes the text match a strong pattern, offer that first. If it already matches one, offer no swaps, because the pattern shows which characters are letters.

### Theme and icon

The app follows Android’s light or dark theme, with Material 3’s standard colors. Android shows `AppTheme` until the first screen is ready, so its background must match the Compose theme in both; `MainActivityTest` checks this. The icon is a made-up plate in a camera’s viewfinder. It has a one-color version, which Android 13 and later can match to the wallpaper.

### Screen readers

The whole app must work with TalkBack. `ui/accessibility` has what the screens share.

- **Announcements.** TalkBack says the result of anything that takes time: reading a photo, a failed photo, a lookup, and saving, removing or testing a token. Use `Modifier.announce`, which sets a pane title.
- **Plates.** Spell plates out, one character at a time, so that O and 0 sound different.
- **Names and values.** Read each pair as one item. Every screen title is a heading.
- **Cropping.** Moving and zooming are also TalkBack actions, and it says where the frame is after each one.
- **Camera zoom.** Zooming in and out are also TalkBack actions on the preview, and it says the zoom after each one.

Compose sends accessibility events only while an accessibility service is on, which UiAutomation does not count as. So the emulator tests cannot check announcements; `AccessibilityTest` does, with Robolectric. Still check with TalkBack on a real phone.

## Privacy

Photos never leave the phone. Only the confirmed plate and state, plus the user’s app token if saved, are sent, and only to NYC Open Data.

- Hold photos in memory and discard them after the lookup succeeds, or when Android closes the app. If the lookup fails, keep the photo so that the user can check the plate. Do not save captured photos to the gallery.
- Request the camera permission only. Do not request location. `ManifestTest` checks that no library adds a permission. The camera runs only while the capture screen is showing.
- Keep no search history in version 1, and include no analytics or crash-reporting SDK.
- Block ML Kit’s usage reporting. It reads photos on the phone, but would also send Google data about the app, the phone and how recognition performed. The app’s manifest removes the components that send it, so ML Kit has nowhere to send the data and discards it. `ManifestTest` checks this. Uploads also need the `ACCESS_NETWORK_STATE` permission, which the app does not have, but do not rely on that alone, because another feature might add it. Google does not document this method, so run `ml_kit_emulator_test` after every ML Kit update.
- Disable HTTP logging in release builds, because request URLs contain plates.
- Set `android:allowBackup="false"` and allow HTTPS only.
- Show this note on the results screen: “Tickets are issued to a vehicle. They do not show who was driving.”

## Errors and edge cases

| Situation | Behavior |
| --- | --- |
| Photo cannot be taken | Say so on the capture screen; the user can try again |
| No text found | Keep the photo on screen; offer Retake, Crop, and Type it |
| Camera permission denied | Photo import and typed entry still work. Explain why the camera is needed and offer Allow camera, which opens Android’s settings if Android no longer asks. Ask without a tap only if the user has not denied it before |
| No camera, or it cannot be used | Say so; photo import and typed entry still work |
| No matching records | “No NYC violations found for ABC1234 (NY). Check the plate and state.” Never call the record clean |
| Offline or timeout (15 seconds) | Keep the confirmed plate and offer Retry |
| HTTP 429, no token saved | Retry twice, after 1 and 3 seconds, then suggest adding a token, with a link to Admin |
| HTTP 429, token saved | Retry twice, after 1 and 3 seconds, then explain that the service is busy |
| Token rejected (HTTP 403) | Say the token was rejected; offer Retry, Open Admin and Look up without token, which applies to one lookup |
| Stored token cannot be decrypted | Clear it, continue without a token, and ask for it again on the confirm screen until a token is saved or the message is dismissed |
| Other server error or changed schema | Show a plain message, Retry and a How’s My Driving NY button |
| One malformed record | Show it with the fields that parsed; do not fail the whole lookup. A record without a summons number counts as a changed schema instead, because leaving it out would make the totals wrong |
| Missing amounts | Show “Not available”, not $0, and leave them out of the total |

## Build milestones

Each milestone ends with an app that builds and runs. The Bazel toolchain comes first because Compose, Robolectric, and the rule versions must work together before anything else can.

1. **Bazel skeleton.** Set up the module file, toolchains, compiler plugins, and a one-screen Compose app.
   - Include one `kt_jvm_test` that uses kotlinx.serialization and one Robolectric test that checks a Compose screen.
   - Add `user.bazelrc` to `.gitignore` and load it from `.bazelrc` with `try-import`.
   - Update the README with setup steps: where to read the Android SDK license, how to accept it, and how to create `user.bazelrc` with the acceptance line. Say that the file is local and must not be committed.
   - Done when: `bazel test //...` passes from a clean checkout after following only the README, with no Android SDK installed and ANDROID\_HOME unset, and the app opens on a phone. Record any version changes in this document.
2. **Data layer.** Build the API client, models, parsing, and summary logic.
   - Fetch distinct `violation` values and record the speed, red light, and bus lane strings in a constants file.
   - Done when: MockWebServer tests cover normal, empty, missing-field, multi-page, 403, and 429 responses, with and without a token.
3. **Typed lookup and Admin.** Build the confirm, results, ticket detail, and Admin screens, plus token storage.
   - Done when: typing a plate on a phone shows the same tickets as the dataset’s website for that plate.
   - Done when: a saved token survives an app restart, Test reports valid and invalid tokens correctly, and Remove stops the header being sent.
4. **Photo import and recognition.** Add the photo picker, ML Kit, and candidate ranking.
   - Done when: parser tests pass for split plates, taxi plates, slogans, dealer frames, and confusable characters.
5. **Camera.** Add preview, guide box, torch, capture, and the permission flow.
   - Done when: capture to confirm takes under 2 seconds on a mid-range phone. `adb logcat -s PlateScanner` shows how long the app took to take each photo and to read it, but not what it read.
6. **Polish.** Add every error state, dark theme, TalkBack labels, an icon, and README sections on building and entering a token.
   - Sign the release APK with a personal key kept outside the repository. Reuse that key, because changing it means reinstalling and entering the token again.
   - Done when: every row in the errors table has been exercised and an optimized APK installs.

**Recognition target:** the correct plate is the first suggestion in at least 80% of 30 daytime test photos, and among the suggestions in 90%. Keep test photos out of version control.

**Published plate photos.** `plate_photos_emulator_test` reads 31 photos of plates from New York and 11 nearby states, published on Wikimedia Commons under free licenses. `photos.json` lists each one’s address, checksum, author, license and plate. Bazel downloads them only to run this test. Commons often refuses downloads of the original files, so the list uses its smaller copies, at most 1920 pixels wide. If Commons ever makes a copy again, its checksum can change: look at the new photo, then update the list. When the test was written, the right plate was first for 25 (81%), among the suggestions for 26 (84%), and the right state was read for 21. The test fails if these fall below 23, 24 and 19. Many of the photos show only the plate, so this checks for changes in recognition and does not replace the 30 daytime photos above.

## Development workflow

Work follows the `github-pr-steps` skill for Claude Code. Each milestone is split into small steps, with one pull request per step. The owner reviews and merges each one, and the next step starts only after that merge. The skill defines the mechanics; this section covers what is specific to this project.

1. Claude Code proposes the steps for one milestone and waits for the owner to agree. Each step makes sense on its own, leaves `main` building with passing tests, and is small enough to review in one sitting.
2. It builds one step on a branch named `claude/ms-N-S-short-name`, where `N` is the milestone, `S` is the step’s number within it, and the short name describes the step. For example, the first step of milestone 1 could be `claude/ms-1-1-bazel-base`. It then opens a pull request against `main` and requests the owner’s review.
3. It waits for the owner. It answers review comments and pushes fixes as new commits, and asks when a comment is ambiguous.
4. The owner runs any phone checks listed in the pull request, then merges. Claude Code never approves or merges, and never pushes to `main`.
5. After the merge, it starts the next step from the updated `main`. After a milestone’s last step, it summarizes the merged pull requests and stops. The owner starts the next milestone in a new session.

Pull requests are opened by the agent’s GitHub App, not from the owner’s account, so the owner can use GitHub’s normal reviews. Commits are still authored by the owner.

**Pull request contents**

- What changed and why, and which milestone and step it is
- How it was tested, with the results, and how any “Done when” item it completes was checked
- A checklist of phone checks for the owner, if the step needs any, with anything not yet verified stated plainly
- Changes to this document, including the step’s box ticked under Progress

### Progress

A new session has no memory of earlier ones, so this list is the record of what is done. A milestone’s first pull request adds its agreed steps as numbered boxes beneath it, matching the numbers in the branch names. Each pull request ticks its own step, and the last one also ticks the milestone, so a tick on `main` means merged.

- [x] Milestone 1: Bazel skeleton
  - [x] 1. Bazel and Kotlin base
  - [x] 2. Android SDK and a minimal app
  - [x] 3. Compose screen
  - [x] 4. Robolectric test and final check
- [x] Milestone 2: Data layer
  - [x] 1. Models and parsing
  - [x] 2. Categories and summary
  - [x] 3. API client
  - [x] 4. Token and errors
- [x] Milestone 3: Typed lookup and Admin
  - [x] 1. Type a plate
  - [x] 2. Results
  - [x] 3. Ticket detail
  - [x] 4. Token storage
  - [x] 5. Admin screen
  - [x] 6. Token test and errors
- [x] Milestone 4: Photo import and recognition
  - [x] 1. Rank plate candidates
  - [x] 2. Read text with ML Kit
  - [x] 3. Pick a photo
  - [x] 4. Crop by hand
  - [x] 5. Test with real plate photos from Wikimedia Commons: download them only to run the test, and list each one’s author and license
- [x] Milestone 5: Camera
  - [x] 1. Capture screen
  - [x] 2. Camera preview, guide box, torch and permission
  - [x] 3. Shutter and Retake
  - [x] 4. Camera emulator test and speed
- [x] Milestone 6: Polish
  - [x] 1. Error states
  - [x] 2. TalkBack
  - [x] 3. Dark theme and icon
  - [x] 4. Optimized APK
  - [x] 5. Signing, README and final checks, including the recognition target

### Continuous integration

`.github/workflows/ci.yml` runs on GitHub’s runners for every pull request and every push to `main`.

- **Jobs.** `test` uses `--config=no-android-sdk`, so it runs even if the SDK license has not been accepted. `android-test` runs the tests tagged `requires-android-sdk` and builds the app, and fails if the license has not been accepted. The emulator tests only run locally.
- **Caches.** Only runs on `main` save caches, and pull requests start from them. This keeps the total under GitHub’s 10 GB limit.
- **Lock file.** CI does not use `--lockfile_mode=error`. `MODULE.bazel.lock` records digests of extension code that depend on Bazel’s digest function, so the check fails if the file was written with `-Dbazel.DigestFunction=SHA1` in a developer’s own bazelrc.
- **Shared action.** Everything that is not specific to this project is in `.github/actions/bazel-test`, which will move to its own repository. It must not depend on the rest of this one.

### Where the work runs

Every milestone runs in a local Claude Code session, because the skill and its GitHub credentials are set up on the owner’s machine.

- **Skill.** `github-pr-steps` is installed in `~/.claude/skills/`. It is not part of this repository.
- **GitHub access.** `GH_TOKEN_FILE` names a file holding the token of the agent’s GitHub App, which needs access to `katre/plate-scanner`. Without it, Claude Code only commits locally.
- **Waiting.** The session stays open while a pull request is in review, and the skill’s script checks for comments and merges. If the session ends, the continuation prompt resumes from the open pull request.
- **Phone checks.** The owner does these before merging.

## Open questions

- [ ] Is street location worth adding next? It requires the fiscal-year datasets.

## Claude Code kickoff prompt

Start milestone 1 in a local clone of `katre/plate-scanner`, with the `github-pr-steps` skill and its GitHub access set up:

```
Read DESIGN.md and follow its development workflow, using the
github-pr-steps skill. Build milestone 1 only. Propose its steps first and
wait for me to agree.

Use Bazel with rules_android and rules_kotlin. Do not add Gradle files.

Before coding, check that Bazelisk is installed. Bazel downloads the Android
SDK and JDK, so do not install them or rely on ANDROID_HOME. Then create a
short CLAUDE.md with the build, test, and install commands and the four
rules below, so later sessions follow them.

License rule: the SDK download needs me to accept the Android SDK license.
Set up .gitignore and the try-import first, then give me the license link
and wait for my yes before creating user.bazelrc with the acceptance line.
Never put that line in .bazelrc or commit user.bazelrc. Ask again if the SDK
version changes. Document these steps in the README.

Commit rule: every commit's author and committer is me, a human:
John Cater <katre@henchmonkey.org>. Set this in git before committing. Never
commit as Claude or add a Co-Authored-By line for a model. When a model
helped, end the message with an Assisted-By line naming the exact model, for
example "Assisted-By: Claude Opus 5.5".

Pull request rule: use the github-pr-steps skill, with one small step per
pull request, on a branch named claude/ms-N-S-short-name (milestone N,
step S). Tick the step under Progress in the same pull request, and the
milestone in its last one. Never push to main, and never approve or merge;
that is mine to do. Do not start the next step until I have merged.

Secrets rule: never commit an app token, a signing key, or photos of real
plates. The token is entered only on the Admin screen; do not add a
build-time setting for it. Use made-up plates and tokens in tests and
fixtures. The only exception is the list of plates in photos already
published on Wikimedia Commons, in the photos.json of the plate photo test:
never commit the photos themselves, and never look those plates up.

If the pinned versions do not work together, find a set that does, tell me
what changed and why, and update DESIGN.md. After the last step is merged,
summarize the milestone and stop.
```

## Continuation prompt

Use this in a new local session to start each of milestones 2 to 6, or to resume a milestone that was interrupted:

```
Read CLAUDE.md and DESIGN.md on main and follow the development workflow,
using the github-pr-steps skill.

If a milestone pull request is open, resume from it. Otherwise work on the
first unticked milestone under Progress: continue with its next unticked
step, or, if no steps are listed yet, propose them and wait for me to agree.
If every milestone is ticked, stop and say so.

If the build stops because the Android SDK license is not accepted or a site
is blocked, stop and tell me what to change. Never accept a license for me.

In milestone 2, check the API fields against a live response before writing
the models. If they differ from DESIGN.md, update it and say so in the pull
request.

Run all tests before opening each pull request, and include the contents
DESIGN.md lists, including any phone checks I need to do. Respond to my
review comments and any CI failures. Do not merge. After the milestone's last
step is merged, summarize it and stop; do not start another milestone.
```
