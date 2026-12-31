"""Prueba pre-push con repositorios y Gradle falsos."""
import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TASKS = ["spotlessCheck", "detekt", "test", "lintDebug", ":app:assembleDebugAndroidTest",
         "koverVerify", ":app:assembleDebug"]
FAKE_GRADLEW = """#!/bin/sh
printf '%s\\n' "$*" >> "$GRADLE_LOG"
if [ "$1" = "--stop" ]; then exit 0; fi
for arg in "$@"; do
  if [ "$arg" = "$FAIL_TASK" ]; then exit 1; fi
done
exit 0
"""


class PrePushTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.repo = self.base / "repo"
        self.repo.mkdir()
        self.terms = self.base / "terms.txt"
        self.terms.write_text("invented = zz99fakeserial\n")
        for src, dst in (("tools/hooks/pre-push", "tools/hooks/pre-push"),
                         ("tools/check.sh", "tools/check.sh"),
                         ("tools/privacy/check_privacy.py", "tools/privacy/check_privacy.py")):
            target = self.repo / dst
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(ROOT / src, target)
            target.chmod(0o755)
        (self.repo / "gradlew").write_text(FAKE_GRADLEW)
        (self.repo / "gradlew").chmod(0o755)
        (self.repo / "README.md").write_text("demo\n")
        self.git("init", "-q")
        self.head = self.commit("Initial")
        self.log = self.base / "gradle.log"

    def git(self, *args):
        subprocess.run(["git", "-c", "user.name=Test", "-c", "user.email=test@local", *args],
                       cwd=self.repo, check=True, capture_output=True)

    def commit(self, message):
        self.git("add", "-A", "-f")
        self.git("commit", "-q", "--allow-empty", "-m", message)
        return subprocess.run(["git", "rev-parse", "HEAD"], cwd=self.repo,
                              check=True, capture_output=True, text=True).stdout.strip()

    def line(self, sha=None):
        return f"refs/heads/main {sha or self.head} refs/heads/main {'0' * 40}"

    def push(self, line, fail=""):
        env = {**os.environ, "LOCKIN_PRIVATE_TERMS": str(self.terms),
               "GRADLE_LOG": str(self.log), "FAIL_TASK": fail, "CI": "1"}
        return subprocess.run(["sh", str(self.repo / "tools/hooks/pre-push")], cwd=self.repo,
                              input=line + "\n", capture_output=True, text=True, env=env)

    def calls(self):
        if not self.log.exists():
            return []
        return [c for c in self.log.read_text().splitlines() if c != "--stop"]

    def test_all_green_pushes_and_runs_every_task_in_order(self):
        result = self.push(self.line())
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(self.calls(), TASKS)
        self.assertIn("--stop", self.log.read_text().splitlines())

    def test_each_failing_task_blocks_and_stops(self):
        for task in TASKS:
            with self.subTest(task):
                self.log.unlink(missing_ok=True)
                result = self.push(self.line(), fail=task)
                self.assertNotEqual(result.returncode, 0)
                self.assertIn(f"falló {task}", result.stderr)
                self.assertEqual(self.calls()[-1], task)

    def test_privacy_failure_stops_before_gradle(self):
        (self.repo / "leak.txt").write_text("zz99fakeserial\n")
        sha = self.commit("Leak")
        result = self.push(self.line(sha))
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("privacidad", result.stderr)
        self.assertEqual(self.calls(), [])

    def test_uncommitted_changes_block_push(self):
        (self.repo / "README.md").write_text("dirty\n")
        result = self.push(self.line())
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("sin commit", result.stderr)
        self.assertEqual(self.calls(), [])

    def test_sha_not_head_blocks_push(self):
        old = self.head
        self.commit("Second")
        result = self.push(self.line(old))
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("no es HEAD", result.stderr)
        self.assertEqual(self.calls(), [])

    def test_delete_only_does_not_build(self):
        line = f"refs/heads/old {'0' * 40} refs/heads/old {self.head}"
        result = self.push(line)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual(self.calls(), [])


if __name__ == "__main__":
    unittest.main()
