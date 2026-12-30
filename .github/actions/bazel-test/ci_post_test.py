import contextlib
import io
import json
import os
import pathlib
import tempfile
import unittest

import ci_post


class CiPostTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.dir = pathlib.Path(temp.name)

    def write(self, path, content=""):
        path = self.dir / path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def events(self, *events):
        lines = [json.dumps({"id": {"started": {}}})] + [json.dumps(e) for e in events]
        return self.write("events.json", "\n".join(lines) + "\n")

    def result_events(self, label, xml, status="PASSED", overall=None, **id):
        """Returns the events for one run of a test, like Bazel's."""
        name = "-".join([label.strip("/").replace(":", "/"), *map(str, id.values())])
        outputs = [
            {"name": f, "uri": self.write(f"logs dir/{name}/{f}", content).as_uri()}
            for f, content in (("test.log", f"log of {name}"), ("test.xml", xml))
        ]
        return [
            {
                "id": {"testResult": {"label": label, **id}},
                "testResult": {"status": status, "testActionOutput": outputs},
            },
            {
                "id": {"testSummary": {"label": label}},
                "testSummary": {"overallStatus": overall or status},
            },
        ]

    def run_main(self, *args):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            ci_post.main([str(a) for a in args])
        return out.getvalue()


class PruneTest(CiPostTest):
    def files(self, *files):
        """Writes files, each with a size and the time it was last used."""
        for name, size, time in files:
            path = self.write(name, "x" * size)
            os.utime(path, ns=(time, time))

    def left(self):
        return {p.name for p in self.dir.rglob("*") if p.is_file()}

    def test_removes_the_largest_files_that_the_build_used(self):
        # The large file is the newest, like an app that is built last.
        self.files(("cas/large", 80, 900), ("cas/medium", 30, 600), ("ac/small", 1, 500))

        result = ci_post.prune_disk_cache(self.dir, 40, 500)

        self.assertEqual(result, ci_post.PruneResult(2, 31, 1, 80))
        self.assertEqual(self.left(), {"medium", "small"})

    def test_removes_the_oldest_unused_files_first(self):
        self.files(("cas/used", 60, 500), ("ac/newer", 30, 499), ("cas/oldest", 1, 100))

        result = ci_post.prune_disk_cache(self.dir, 90, 500)

        self.assertEqual(result, ci_post.PruneResult(2, 90, 1, 1))
        self.assertEqual(self.left(), {"used", "newer"})

    def test_keeps_everything_at_the_limit(self):
        self.files(("a", 2, 100))
        self.assertEqual(ci_post.prune_disk_cache(self.dir, 2, 500), ci_post.PruneResult(1, 2))

    def test_ignores_a_missing_directory(self):
        result = ci_post.prune_disk_cache(self.dir / "missing", 10, 0)
        self.assertEqual(result, ci_post.PruneResult())


PASS = '<testsuite><testcase name="t" time="1"/></testsuite>'
FAIL = '<testsuite><testcase name="t" time="1"><failure>why</failure></testcase></testsuite>'


class ResultsTest(CiPostTest):
    def read(self, *events):
        return ci_post.read_results(self.events(*events))

    def test_reads_passes_failures_and_skips(self):
        xml = """<testsuites><testsuite>
            <testcase name="passes" time="1.5"/>
            <testcase name="fails" time="0.5"><failure message="short">long</failure></testcase>
            <testcase name="crashes"><error message="exited with 1"/></testcase>
            <testcase name="skips" time="bad"><skipped/></testcase>
        </testsuite></testsuites>"""
        result = self.read(*self.result_events("//a:x", xml, "FAILED"))["//a:x"]
        self.assertFalse(result.ok)
        self.assertEqual((result.tests, result.skipped, result.seconds), (4, 1, 2.0))
        self.assertEqual(result.failures, [("fails", "long"), ("crashes", "exited with 1")])

    def test_combines_shards(self):
        result = self.read(
            *self.result_events("//a:x", PASS, shard=1),
            *self.result_events("//a:x", PASS, shard=2),
        )["//a:x"]
        self.assertTrue(result.ok)
        self.assertEqual((result.tests, result.failed_logs), (2, []))

    def test_only_counts_the_last_attempt(self):
        result = self.read(
            *self.result_events("//a:x", FAIL, "FAILED", "FLAKY", attempt=1),
            *self.result_events("//a:x", PASS, "PASSED", "FLAKY", attempt=2),
        )["//a:x"]
        self.assertTrue(result.ok)
        self.assertEqual((result.status, result.tests, result.failures), ("FLAKY", 1, []))

    def test_a_failure_in_any_configuration_counts(self):
        result = self.read(
            *self.result_events("//a:x", FAIL, "FAILED", configuration={"id": "1"}),
            *self.result_events("//a:x", PASS, "PASSED", configuration={"id": "2"}),
        )["//a:x"]
        self.assertEqual((result.status, result.tests), ("FAILED", 2))

    def test_a_timeout_without_a_failed_test_case(self):
        result = self.read(*self.result_events("//a:x", PASS, "TIMEOUT"))["//a:x"]
        self.assertFalse(result.ok)
        self.assertIn("See the test's log", result.failures[0][1])

    def test_an_unreadable_report(self):
        result = self.read(*self.result_events("//a:x", "<testsuite><testc"))["//a:x"]
        self.assertIn("Unreadable report", result.failures[0][1])

    def test_targets_that_do_not_build(self):
        results = self.read(
            {"id": {"targetCompleted": {"label": "//a:ok"}}, "completed": {"success": True}},
            {
                "id": {"targetCompleted": {"label": "//a:broken"}},
                "completed": {"failureDetail": {"message": "oops"}},
            },
            {
                "id": {"configuredLabel": {"label": "//a:missing"}},
                "aborted": {"reason": "ANALYSIS_FAILURE", "description": "no such dep"},
            },
            {
                "id": {"targetConfigured": {"label": "//a:missing"}},
                "aborted": {"reason": "ANALYSIS_FAILURE"},
            },
            {
                "id": {"targetCompleted": {"label": "//a:skipped"}},
                "aborted": {"reason": "SKIPPED"},
            },
        )
        self.assertEqual(
            {label: (r.status, r.failures) for label, r in results.items()},
            {
                "//a:broken": ("FAILED_TO_BUILD", [("", "oops")]),
                "//a:missing": ("FAILED_TO_BUILD", [("", "no such dep")]),
            },
        )

    def test_copies_only_failed_logs(self):
        results = self.read(
            *self.result_events("//a/b:pass", PASS),
            *self.result_events("//a/b:fail", FAIL, "FAILED"),
        )
        self.assertEqual(ci_post.copy_failed_logs(results, self.dir / "out"), 1)
        copied = list((self.dir / "out").iterdir())
        self.assertEqual([p.name for p in copied], ["a_b_fail.1.log"])
        self.assertEqual(copied[0].read_text(), "log of a/b/fail")


class SummaryTest(unittest.TestCase):
    def test_lists_failed_targets_first(self):
        summary = ci_post.format_summary(
            {
                "//a:pass": ci_post.TargetResult("PASSED", 2, 1, 1.25),
                "//b:fail": ci_post.TargetResult("TIMEOUT", 1, 0, 3, [("t", "one\n\ntwo")]),
            },
            "Tests",
        )
        self.assertIn("### Tests", summary)
        self.assertIn("| ✅ | //a:pass | Passed | 2 | 0 | 1 | 1.2 s |", summary)
        self.assertIn("| ❌ | //b:fail | Timeout | 1 | 1 | 0 | 3.0 s |", summary)
        self.assertLess(summary.index("//b:fail"), summary.index("//a:pass"))
        self.assertIn("<pre>one&#10;&#10;two</pre>", summary)

    def test_escapes_test_output(self):
        failures = [("a|b", "</pre><img src=x> [link](url) `code`")]
        summary = ci_post.format_summary({"//a:t": ci_post.TargetResult("FAILED", 1, 0, 0, failures)}, "T")
        self.assertIn("a&#124;b", summary)
        self.assertNotIn("<img", summary)
        self.assertNotIn("[link]", summary)
        self.assertEqual(summary.count("</pre>"), 1)

    def test_limits_failures(self):
        failures = [(f"t{i}", "x" * 5000) for i in range(60)]
        summary = ci_post.format_summary({"//a:t": ci_post.TargetResult("FAILED", 60, 0, 0, failures)}, "T")
        self.assertEqual(summary.count("<details>"), 50)
        self.assertIn("10 more failures are not shown.", summary)
        self.assertNotIn("x" * 2001, summary)

    def test_no_results(self):
        self.assertIn("No test results", ci_post.format_summary({}, "Tests"))


class MainTest(CiPostTest):
    def test_adds_to_the_summary_and_prunes(self):
        events = self.events(*self.result_events("//a:x", FAIL, "FAILED"))
        self.write("cache/cas/x", "x" * 2048)
        summary = self.write("summary.md", "Before\n")

        out = self.run_main(
            "--disk-cache", self.dir / "cache", "--disk-cache-max-size", "1K",
            "--build-events", events, "--failed-logs", self.dir / "failed",
            "--title", "My tests", "--summary", summary,
        )

        self.assertIn("1 targets", out)
        self.assertTrue((self.dir / "failed/a_x.1.log").exists())
        self.assertIn("removed 1 ", out)
        self.assertFalse((self.dir / "cache/cas/x").exists())
        text = summary.read_text(encoding="utf-8")
        self.assertTrue(text.startswith("Before\n### My tests\n"))

    def test_bazel_did_not_start(self):
        summary = self.dir / "summary.md"
        self.run_main("--build-events", self.dir / "missing", "--summary", summary)
        self.assertIn("No test results", summary.read_text(encoding="utf-8"))

    def test_rejects_bad_arguments(self):
        for args in (["--disk-cache-max-size=lots"], ["--nope"], ["--build-events=x"], ["--failed-logs=x"]):
            with self.subTest(args), contextlib.redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit) as e:
                    ci_post.main(args)
                self.assertEqual(e.exception.code, 2)

    def test_parse_size(self):
        for text, size in {"0": 0, "123": 123, "2k": 2048, "5G": 5 << 30, "1T": 1 << 40}.items():
            self.assertEqual(ci_post.parse_size(text), size)


if __name__ == "__main__":
    unittest.main()
