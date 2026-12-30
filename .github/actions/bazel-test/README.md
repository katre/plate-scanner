# bazel-test

A GitHub action that runs `bazel test`, with Bazel's caches saved between runs and
a summary of the results. It is part of this repository for now, but is meant to
move to its own, so it must not depend on anything outside this directory.

```yaml
- uses: actions/checkout@v7
- uses: ./.github/actions/bazel-test
  with:
    save-cache: ${{ github.ref == 'refs/heads/main' }}
```

The project needs a `.bazelversion` file and a `MODULE.bazel.lock`. The runner needs
Bazelisk and Python 3, which GitHub's Ubuntu runners have.

## Inputs

All are optional.

| Input | Default | Meaning |
|---|---|---|
| `targets` | `//...` | Target patterns to test, separated by spaces. |
| `test-flags` | | Extra flags for `bazel test`, separated by spaces. |
| `bazelrc` | | Extra lines for the bazelrc file used for this run. |
| `cache-name` | `default` | Separates the caches of jobs that build different things. |
| `save-cache` | `false` | Whether to save the caches after the tests. |
| `disk-cache-max-size` | `2G` | The size to keep the disk cache under. |

## Caches

Only save caches on the default branch. Every branch and pull request can read
those, but a cache saved by a pull request is only visible to that pull request,
and counts toward the repository's limit of 10 GB.

| Cache | A new one is saved when | Starts from |
|---|---|---|
| Bazel itself | `.bazelversion` changes | Nothing |
| Downloads | `.bazelversion`, `MODULE.bazel`, `MODULE.bazel.lock` or a `maven_install.json` changes. If the run fails, what it downloaded is saved separately. | What a failed run downloaded, if there is no complete cache yet. Otherwise nothing if this run saves it, so that old downloads don't pile up, or the latest one if it doesn't. |
| Disk cache | Every run that saves caches, even if a test fails | The latest one |

GitHub deletes caches that nothing has used for 7 days, and the least recently used
ones when the repository is over its limit.

## Results

`ci_post.py` runs after the tests. It adds a table of the results to the run's
summary page. If tests fail, their logs are uploaded as
`failed-test-logs-<cache-name>`.

It also keeps the disk cache under its limit. It first deletes files that the build did
not use, starting with the oldest, and then the largest ones. A few large files, such as
apps, usually take up most of the space, and Bazel can make them again from the rest.
