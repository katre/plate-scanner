"""Downloads parts of the Android SDK that only some targets need.

hermetic_android_toolchains can also provide the emulator and system images, but
then every Android build downloads them. A separate repository for each one is
only downloaded when a target that uses it is built.
"""

_LICENSE_ENV = "ACCEPTED_ANDROID_SDK_LICENSE_VERSION"

def _android_sdk_archive_impl(repository_ctx):
    # Make the same check as hermetic_android_toolchains.
    if repository_ctx.getenv(_LICENSE_ENV) != repository_ctx.attr.license_version:
        fail("Read and accept the Android SDK license first, then set {} to {} in user.bazelrc. See README.md.".format(
            _LICENSE_ENV,
            repository_ctx.attr.license_version,
        ))

    repository_ctx.download_and_extract(
        url = "https://dl.google.com/android/repository/" + repository_ctx.attr.path,
        sha256 = repository_ctx.attr.sha256,
        strip_prefix = repository_ctx.attr.strip_prefix,
    )
    repository_ctx.file("BUILD.bazel", """\
package(default_visibility = ["//visibility:public"])

exports_files({exports})

filegroup(
    name = "files",
    srcs = glob(["**"], exclude = ["BUILD.bazel"]),
)
""".format(exports = repr(repository_ctx.attr.exports)))
    return repository_ctx.repo_metadata(reproducible = True)

android_sdk_archive = repository_rule(
    implementation = _android_sdk_archive_impl,
    doc = "Downloads one archive from Google's Android SDK repository, if its " +
          "license has been accepted.",
    attrs = {
        "exports": attr.string_list(
            doc = "Files that other packages can refer to by name.",
        ),
        "license_version": attr.string(
            doc = "The SDK version whose license must have been accepted.",
            mandatory = True,
        ),
        "path": attr.string(
            doc = "The path of the archive in the SDK repository.",
            mandatory = True,
        ),
        "sha256": attr.string(mandatory = True),
        "strip_prefix": attr.string(),
    },
)
