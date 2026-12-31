"""Plants invented data in throwaway repositories and expects the checker to catch each piece."""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

CHECKER = Path(__file__).with_name("check_privacy.py")
PLANTED = {
    "private-key": "-----BEGIN RSA " + "PRIVATE KEY-----",
    "github-token": "ghp" + "_" + "a1" * 15,
    "cloud-token": "AKIA" + "ABCDEFGH12345678",
    "jwt": "eyJ" + "a" * 20 + "." + "b" * 20,
    "password": "storePass" + "word=hunter2hunter2",
    "url-credentials": "https://someone:" + "pass@host.test/x",
    "email": "someone" + "@" + "mail.test",
    "home-path": "/home/" + "someone/project",
    "mac-address": "aa:bb:cc:" + "dd:ee:ff",
    "private-ip": "192.168" + ".1.20",
    "owner-serial": "zz99fakeserial",
}


class CheckPrivacyTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name, "repo")
        self.repo.mkdir()
        self.terms = Path(self.temp.name, "terms.txt")
        self.terms.write_text("# invented\nowner-serial = zz99fakeserial\n")
        self.git("init", "-q")
        self.commit("README.md", "Nothing personal here.\n", "First commit")

    def git(self, *args):
        identity = ["-c", "user.name=Test", "-c", "user.email=test@local", "-c", "core.hooksPath=/dev/null"]
        subprocess.run(["git", *identity, *args], cwd=self.repo, check=True, capture_output=True)

    def commit(self, name, text, message):
        Path(self.repo, name).write_text(text)
        self.git("add", "-A", "-f")
        self.git("commit", "-q", "-m", message)

    def check(self, *args):
        env = {**os.environ, "LOCKIN_PRIVATE_TERMS": str(self.terms)}
        result = subprocess.run([sys.executable, str(CHECKER), *args], cwd=self.repo, env=env, capture_output=True, text=True)
        return result.returncode, result.stdout

    def test_clean_repository_passes(self):
        self.assertEqual(self.check()[0], 0)

    def test_every_rule_catches_its_data_in_a_file_without_printing_it(self):
        for rule, value in PLANTED.items():
            with self.subTest(rule):
                Path(self.repo, "note.md").write_text(f"text\n{value}\n")
                code, output = self.check("--files-only")
                self.assertEqual(code, 1)
                self.assertIn(f"FOUND {rule}: note.md:2", output)
                self.assertNotIn(value, output)

    def test_data_deleted_later_is_still_found_in_history(self):
        self.commit("note.md", "zz99fakeserial\n", "Add")
        self.git("rm", "-q", "note.md")
        self.git("commit", "-q", "-m", "Remove")
        self.assertEqual(self.check("--files-only")[0], 0)
        self.assertEqual(self.check()[0], 1)

    def test_commit_message_is_scanned(self):
        self.commit("a.md", "fine\n", "Tested on zz99fakeserial")
        self.assertEqual(self.check()[0], 1)

    def test_author_email_is_scanned(self):
        self.git("-c", f"user.email={PLANTED['email']}", "commit", "-q", "--allow-empty", "-m", "Other author")
        self.assertEqual(self.check()[0], 1)

    def test_image_metadata_is_scanned(self):
        Path(self.repo, "shot.png").write_bytes(b"\x89PNG\x00\xff" + b"zz99fakeserial" + b"\x00")
        self.assertEqual(self.check("--files-only")[0], 1)

    def test_forbidden_files_fail_even_when_empty(self):
        for name in ("release.keystore", "local.properties", "keystore.properties", "app.apk", ".env"):
            with self.subTest(name):
                Path(self.repo, name).write_text("")
                self.assertIn(f"FOUND forbidden-file: {name}", self.check("--files-only")[1])
                Path(self.repo, name).unlink()

    def test_missing_or_empty_private_list_is_not_a_pass(self):
        self.terms.write_text("# nothing\n")
        self.assertEqual(self.check()[0], 2)
        self.terms.unlink()
        self.assertEqual(self.check()[0], 2)
        self.assertEqual(self.check("--generic-only")[0], 0)


if __name__ == "__main__":
    unittest.main()
