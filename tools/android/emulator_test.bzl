"""A test that runs an app's instrumentation in an Android emulator."""

load("@rules_android//providers:providers.bzl", "ApkInfo")

def _emulator_test_impl(ctx):
    app = ctx.attr.app[ApkInfo].signed_apk
    test_app = ctx.attr.test_app[ApkInfo].signed_apk
    image_properties = [
        file
        for file in ctx.files._system_image
        if file.basename == "source.properties"
    ]
    if len(image_properties) != 1:
        fail("Expected one source.properties in the system image, got", image_properties)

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
            "%{image_properties}": image_properties[0].short_path,
            "%{instrumentation}": ctx.attr.instrumentation,
            "%{test_app}": test_app.short_path,
        },
    )

    runfiles = ctx.runfiles(
        files = [app, test_app] + ctx.files._aapt2 + ctx.files._system_image +
                ctx.files._system_image_extra + ctx.files._emulator_runtime,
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

emulator_test = rule(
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
            allow_files = True,
            cfg = "exec",
            default = "@androidsdk//:emulator",
            executable = True,
        ),
        "_emulator_runtime": attr.label(
            cfg = "exec",
            default = "@androidsdk//:emulator_runtime",
        ),
        "_system_image": attr.label(
            default = "@androidsdk//:emulator_images_android_30_x86_64",
        ),
        "_system_image_extra": attr.label(
            default = "@androidsdk//:emulator_images_android_30_x86_64_qemu2_extra",
        ),
        "_template": attr.label(
            allow_single_file = True,
            default = "emulator_test.sh",
        ),
    },
)
