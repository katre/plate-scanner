"""Runs after `bazel test` in CI, to do two things that Bazel and GitHub don't.

- Keeps the disk cache under a size limit, by deleting files that the build did
  not use, and then the largest ones. Bazel can delete the oldest files itself, but
  only once its server has been idle for a while, which never happens in CI.
- Writes a Markdown summary of the test results, and collects the logs of the
  tests that failed. It finds them with Bazel's build event file, because
  bazel-testlogs leaves out tests that are built for another platform, as Android
  tests are.

This is run directly with the runner's Python, so it only uses the standard
library.
"""

import argparse
import dataclasses
import html
import json
import os
import pathlib
import re
import shutil
import sys
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

# Keep the summary readable, and under GitHub's limit of 1 MiB.
_MAX_FAILURES = 50
_MAX_MESSAGE_LENGTH = 2000

@dataclasses.dataclass
class PruneResult:
    kept_files: int = 0
    kept_bytes: int = 0
    removed_files: int = 0
    removed_bytes: int = 0


def prune_disk_cache(directory, limit, build_start_ns):
    """Deletes files until the rest fit in limit bytes.

    First the files that the build did not use, starting with the oldest. Bazel
    updates a file's modification time when it uses it. Then the largest ones: a few
    files take up most of the space, and Bazel only has to repeat the few actions
    that made them. Deleting the oldest of these instead would lose thousands of
    small files, and with them nearly every action.
    """
    files = []
    for root, _, names in os.walk(directory):
        for name in names:
            path = os.path.join(root, name)
            stat = os.lstat(path)
            unused_ns = max(0, build_start_ns - stat.st_mtime_ns)
            files.append((unused_ns, stat.st_size, path))

    result = PruneResult()
    total = 0
    for _, size, path in sorted(files):
        total += size
        if total <= limit:
            result.kept_files += 1
            result.kept_bytes += size
        else:
            os.remove(path)
            result.removed_files += 1
            result.removed_bytes += size
    return result


@dataclasses.dataclass
class TargetResult:
    # Bazel's status, such as PASSED, FLAKY, FAILED or TIMEOUT.
    status: str = "NO_STATUS"
    tests: int = 0
    skipped: int = 0
    seconds: float = 0
    # The name and message of each failed test.
    failures: list = dataclasses.field(default_factory=list)
    # The log of each run and shard that failed.
    failed_logs: list = dataclasses.field(default_factory=list)

    @property
    def ok(self):
        return self.status in ("PASSED", "FLAKY")


def read_results(build_events):
    """Reads Bazel's --build_event_json_file.

    Returns:
      A TargetResult for the label of each test, and of each other target that
      failed to build.
    """
    results = {}
    attempts = {}
    with open(build_events, encoding="utf-8") as f:
        for line in f:
            event = json.loads(line)
            kind, id = next(iter(event["id"].items()), ("", {}))
            label = id.get("label")
            if kind == "testResult":
                # Only the last attempt counts. Attempts are listed in order.
                run = (label, _config(id), id.get("run"), id.get("shard"))
                attempts[run] = event["testResult"]
            elif kind == "testSummary" and "testSummary" in event:
                result = results.setdefault(label, TargetResult())
                status = event["testSummary"].get("overallStatus", "NO_STATUS")
                # A test can be run in more than one configuration.
                if result.ok or result.status == "NO_STATUS":
                    result.status = status
            elif (error := _build_error(kind, event)) is not None:
                result = results.setdefault(label, TargetResult())
                result.status = "FAILED_TO_BUILD"
                if error:
                    result.failures = [("", error)]

    for (label, *_), attempt in attempts.items():
        _add_attempt(results.setdefault(label, TargetResult()), attempt)
    return results


def _config(id):
    return id.get("configuration", {}).get("id")


def _build_error(kind, event):
    """Returns the message if this event is a target failing to build, or None."""
    if kind not in ("targetConfigured", "configuredLabel", "targetCompleted"):
        return None
    if "aborted" in event:
        if event["aborted"].get("reason") in ("SKIPPED", "NO_BUILD"):
            return None
        return event["aborted"].get("description", "")
    if kind == "targetCompleted" and not event.get("completed", {}).get("success"):
        return event.get("completed", {}).get("failureDetail", {}).get("message", "")
    return None


def _add_attempt(result, attempt):
    files = {
        f["name"]: pathlib.Path(
            urllib.request.url2pathname(urllib.parse.urlparse(f["uri"]).path)
        )
        for f in attempt.get("testActionOutput", [])
        if f.get("uri", "").startswith("file:")
    }
    passed = attempt.get("status") == "PASSED"
    if not passed and "test.log" in files:
        result.failed_logs.append(files["test.log"])

    failures = []
    if "test.xml" in files:
        try:
            cases = list(ET.parse(files["test.xml"]).getroot().iter("testcase"))
        except (ET.ParseError, OSError) as e:
            cases = []
            failures.append(("test.xml", f"Unreadable report: {e}"))
        for case in cases:
            result.tests += 1
            result.seconds += _seconds(case.get("time"))
            if case.find("skipped") is not None:
                result.skipped += 1
            problem = case.find("failure")
            if problem is None:
                problem = case.find("error")
            if problem is not None:
                message = (problem.text or "").strip() or problem.get("message", "")
                failures.append((case.get("name", ""), message))
    if not passed and not failures:
        failures.append(("", "No test reported a failure. See the test's log."))
    result.failures += failures


def copy_failed_logs(results, directory):
    """Copies the logs of failed tests to directory, and returns how many."""
    count = 0
    for label, result in results.items():
        for i, log in enumerate(result.failed_logs, start=1):
            if not log.is_file():
                continue
            target = re.sub(r"[^A-Za-z0-9_.-]+", "_", label).strip("_")
            os.makedirs(directory, exist_ok=True)
            shutil.copyfile(log, pathlib.Path(directory, f"{target}.{i}.log"))
            count += 1
    return count


def _seconds(value):
    try:
        return float(value or 0)
    except ValueError:
        return 0


def format_summary(results, title):
    """Returns the test results as Markdown."""
    lines = [f"### {title}", ""]
    if not results:
        lines.append("No test results were found. See the log for errors.")
        return "\n".join(lines) + "\n"

    lines += [
        "| | Target | Status | Tests | Failed | Skipped | Time |",
        "|---|---|---|--:|--:|--:|--:|",
    ]
    # Failed targets first.
    for label, r in sorted(results.items(), key=lambda i: (i[1].ok, i[0])):
        lines.append(
            f"| {'✅' if r.ok else '❌'} | {_escape(label)} "
            f"| {r.status.replace('_', ' ').capitalize()} | {r.tests} "
            f"| {len(r.failures) if r.tests else 0} | {r.skipped} | {r.seconds:.1f} s |"
        )

    failures = [
        (label, name, message)
        for label, r in sorted(results.items())
        for name, message in r.failures
    ]
    for label, name, message in failures[:_MAX_FAILURES]:
        if len(message) > _MAX_MESSAGE_LENGTH:
            message = message[:_MAX_MESSAGE_LENGTH] + "\n..."
        lines += [
            "",
            f"<details><summary>{_escape(label)} {_escape(name)}</summary>",
            "",
            # Blank lines would end the HTML block.
            "<pre>" + _escape(message).replace("\n", "&#10;") + "</pre>",
            "",
            "</details>",
        ]
    if len(failures) > _MAX_FAILURES:
        lines += ["", f"{len(failures) - _MAX_FAILURES} more failures are not shown."]
    return "\n".join(lines) + "\n"


def _escape(text):
    """Escapes text for use inside an HTML element in a Markdown table."""
    text = html.escape(text)
    return re.sub(r"[|`*_\[\]\\~]", lambda m: f"&#{ord(m[0])};", text)


def parse_size(text):
    """Parses a number of bytes, with an optional K, M, G or T suffix."""
    match = re.fullmatch(r"(\d+)([KMGT]?)", text.strip().upper())
    if not match:
        raise argparse.ArgumentTypeError(f"invalid size: {text!r}")
    return int(match[1]) << (10 * " KMGT".index(match[2] or " "))


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--disk-cache", help="The disk cache to prune.")
    parser.add_argument("--disk-cache-max-size", type=parse_size, default="2G")
    parser.add_argument(
        "--build-start-file",
        help="A file written just before the build. Files in the disk cache that are "
        "older were not used, so they are deleted first.",
    )
    parser.add_argument("--build-events", help="Bazel's --build_event_json_file.")
    parser.add_argument("--failed-logs", help="Where to copy failed tests' logs.")
    parser.add_argument("--title", default="Tests")
    parser.add_argument("--summary", help="The file to add the summary to.")
    args = parser.parse_args(argv)
    if bool(args.build_events) != bool(args.summary):
        parser.error("--build-events and --summary must be used together")
    if args.failed_logs and not args.build_events:
        parser.error("--failed-logs needs --build-events")

    if args.build_start_file and not args.disk_cache:
        parser.error("--build-start-file needs --disk-cache")

    if args.build_events:
        # Bazel writes no file if it fails to start.
        exists = os.path.exists(args.build_events)
        results = read_results(args.build_events) if exists else {}
        with open(args.summary, "a", encoding="utf-8") as f:
            f.write(format_summary(results, args.title))
        print(f"Summarized the results of {len(results)} targets.")
        if args.failed_logs:
            count = copy_failed_logs(results, args.failed_logs)
            print(f"Copied the logs of {count} failed test runs.")

    if args.disk_cache:
        start = os.stat(args.build_start_file).st_mtime_ns if args.build_start_file else 0
        r = prune_disk_cache(args.disk_cache, args.disk_cache_max_size, start)
        print(
            f"Disk cache: kept {r.kept_files} files ({r.kept_bytes >> 20} MiB), "
            f"removed {r.removed_files} ({r.removed_bytes >> 20} MiB)."
        )


if __name__ == "__main__":
    main(sys.argv[1:])
