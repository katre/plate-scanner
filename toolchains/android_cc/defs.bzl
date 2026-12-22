"""A placeholder C++ toolchain configuration."""

load("@rules_cc//cc/common:cc_common.bzl", "cc_common")
load("@rules_cc//cc/toolchains:cc_toolchain_config_info.bzl", "CcToolchainConfigInfo")

def _placeholder_cc_toolchain_config_impl(ctx):
    return cc_common.create_cc_toolchain_config_info(
        ctx = ctx,
        toolchain_identifier = "android-placeholder",
        compiler = "none",
    )

placeholder_cc_toolchain_config = rule(
    implementation = _placeholder_cc_toolchain_config_impl,
    doc = "Describes a C++ toolchain that has no tools.",
    provides = [CcToolchainConfigInfo],
)
