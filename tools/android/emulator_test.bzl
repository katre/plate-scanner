"""A test that runs an app's instrumentation in an Android emulator."""

load("@rules_android//providers:providers.bzl", "ApkInfo")

def _emulator_test_impl(ctx):
    app = ctx.attr.app[ApkInfo].signed_apk
    test_app = ctx.attr.test_app[ApkInfo].signed_apk
    script = ctx.actions.declare_file(ctx.label.name + ".sh")
    ctx.actions.expand_template(
        template = ctx.file._template,
        output = script,
        is_executable = True,
        substitutions = {
            "%{aapt2}": ctx.files._aapt2[0].short_path,
            "%{adb}": ctx.executable._adb.short_path,
            "%{app}": app.short_path,
            "%{emulator}": ctx.executable._emulator.short_path,
            "%{image_properties}": ctx.file._image_properties.short_path,
            "%{instrumentation}": ctx.attr.instrumentation,
            "%{test_app}": test_app.short_path,
        },
    )

    runfiles = ctx.runfiles(
        files = [app, test_app] + ctx.files._aapt2 + ctx.files._system_image +
                ctx.files._emulator_files,
    )
    runfiles = runfiles.merge_all([
        dep[DefaultInfo].default_runfiles
        for dep in [ctx.attr._aapt2, ctx.attr._adb, ctx.attr._emulator]
    ])
    return [DefaultInfo(
        executable = script,
        runfiles = runfiles.merge(ctx.runfiles([
            ctx.executable._adb,
            ctx.executable._emulator,
        ])),
    )]

_emulator_test = rule(
    implementation = _emulator_test_impl,
    doc = "Starts an emulator, installs both apps, and runs the instrumentation. " +
          "It passes if the instrumentation finishes with RESULT_OK.",
    test = True,
    attrs = {
        "app": attr.label(
            doc = "The app to test.",
            mandatory = True,
            providers = [ApkInfo],
        ),
        "instrumentation": attr.string(
            doc = "The full class name of the Instrumentation to run.",
            mandatory = True,
        ),
        "test_app": attr.label(
            doc = "The app that contains the instrumentation.",
            mandatory = True,
            providers = [ApkInfo],
        ),
        "_aapt2": attr.label(
            cfg = "exec",
            default = "@androidsdk//:aapt2",
        ),
        "_adb": attr.label(
            allow_single_file = True,
            cfg = "exec",
            default = "@androidsdk//:platform-tools/adb",
            executable = True,
        ),
        "_emulator": attr.label(
            allow_single_file = True,
            cfg = "exec",
            default = "@android_emulator//:emulator",
            executable = True,
        ),
        "_emulator_files": attr.label(
            cfg = "exec",
            default = "@android_emulator//:files",
        ),
        "_image_properties": attr.label(
            allow_single_file = True,
            default = "@android_system_image//:source.properties",
        ),
        "_system_image": attr.label(
            default = "@android_system_image//:files",
        ),
        "_template": attr.label(
            allow_single_file = True,
            default = "emulator_test.sh",
        ),
    },
)

def emulator_test(name, tags = [], **kwargs):
    """Starts an emulator, installs both apps, and runs the instrumentation.

    Args:
      name: The name of the test.
      tags: Tags for the test. "requires-android-sdk" is added to them, so that
        --config=no-android-sdk skips it.
      **kwargs: Other attributes of the rule above.
    """
    _emulator_test(
        name = name,
        tags = tags + ["requires-android-sdk"],
        **kwargs
    )
