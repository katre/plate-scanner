"""A rule for tests that run Android code on the JVM with Robolectric."""

load("@rules_kotlin//kotlin:android.bzl", "kt_android_local_test")

def robolectric_test(name, deps = [], tags = [], **kwargs):
    """A kt_android_local_test that downloads only one version of Android.

    By default, kt_android_local_test downloads every version that Robolectric
    supports: 14 of them, up to 250 MB each.

    Args:
      name: The name of the test.
      deps: The libraries the test needs. Robolectric is added to them.
      tags: Tags for the test. "requires-android-sdk" is added to them, so that
        --config=no-android-sdk skips it.
      **kwargs: Other attributes of kt_android_local_test.
    """
    kt_android_local_test(
        name = name,
        robolectric_properties_file = "//tools/robolectric:deps_properties",
        tags = tags + ["requires-android-sdk"],
        deps = deps + ["//tools/robolectric"],
        **kwargs
    )
