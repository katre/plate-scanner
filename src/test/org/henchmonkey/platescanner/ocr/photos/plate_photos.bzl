"""Downloads the photos that the plate photo test reads."""

def _plate_photos_impl(repository_ctx):
    # A copy of the list, so that the test app can read the expected answers.
    photo_list = repository_ctx.read(repository_ctx.attr.photo_list)
    repository_ctx.file("assets/photos.json", photo_list)

    # One at a time, because Wikimedia Commons refuses many downloads at once.
    for photo in json.decode(photo_list):
        repository_ctx.download(
            url = photo["url"],
            output = "assets/" + photo["file"],
            sha256 = photo["sha256"],
        )
    repository_ctx.file("BUILD.bazel", """\
filegroup(
    name = "assets",
    testonly = True,
    srcs = glob(["assets/**"]),
    visibility = ["//visibility:public"],
)
""")
    return repository_ctx.repo_metadata(reproducible = True)

plate_photos = repository_rule(
    implementation = _plate_photos_impl,
    doc = "Downloads photos, but only when a target that uses them is built.",
    attrs = {
        "photo_list": attr.label(
            doc = "A JSON list of the photos. Each has a file name, URL and SHA-256.",
            allow_single_file = True,
            mandatory = True,
        ),
    },
)
