"""A rule for tests that run Android code on the JVM with Robolectric."""

load("@rules_kotlin//kotlin:android.bzl", "kt_android_local_test")

def robolectric_test(name, deps = [], **kwargs):
    """A kt_android_local_test that downloads only one version of Android.

    By default, kt_android_local_test downloads every version that Robolectric
    supports: 14 of them, up to 250 MB each.

    Args:
      name: The name of the test.
      deps: The libraries the test needs. Robolectric is added to them.
      **kwargs: Other attributes of kt_android_local_test.
    """
    kt_android_local_test(
        name = name,
        robolectric_properties_file = "//tools/robolectric:deps_properties",
        deps = deps + ["//tools/robolectric"],
        **kwargs
    )
