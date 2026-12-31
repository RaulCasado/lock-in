#!/usr/bin/env python3
"""Fails when the repository contains secrets or personal data.

Scans the working tree and every commit reachable from the given refs: file contents, file names, commit
messages and authors. Owner-specific terms live OUTSIDE the repository, one `name = regex` per line, in
~/.config/lock-in/private-terms.txt (or $LOCKIN_PRIVATE_TERMS). Matches are reported by rule name, never by value.

Exit codes: 0 clean, 1 something was found, 2 could not verify (for instance, the private list is missing).
"""
import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

GENERIC = {
    "private-key": r"-----BEGIN [A-Z ]*PRIVATE KEY",
    "github-token": r"\bgh[pousr]_[A-Za-z0-9]{20,}|\bgithub_pat_[A-Za-z0-9_]{20,}",
    "cloud-token": r"\bAKIA[0-9A-Z]{16}\b|\bAIza[0-9A-Za-z_-]{30,}|\bsk-[A-Za-z0-9_-]{20,}|\bxox[abprs]-[A-Za-z0-9-]{10,}",
    "jwt": r"\beyJ[A-Za-z0-9_-]{15,}\.[A-Za-z0-9_-]{10,}",
    "password": r"(?i)\b(?:store|key)?_?(?:password|passwd|secret|api_?key)\s*[:=]\s*[\"']?(?!keystoreProperties)[^\s\"'(){}$<]{6,}",
    "url-credentials": r"https?://[^/\s:@]+:[^@\s/]+@",
    "email": r"\b[\w.+-]+@(?!local\b|example\.|users\.noreply\.github\.com|github\.com)[\w-]+\.[a-z]{2,}\b(?!/)",
    "home-path": r"/(?:home|Users)/(?!user\b|you\b|runner\b)[A-Za-z][\w.-]*/",
    "mac-address": r"(?i)\b(?:[0-9a-f]{2}:){5}[0-9a-f]{2}\b(?!:)",
    "private-ip": r"\b(?:192\.168|10\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b",
}
FORBIDDEN_NAMES = re.compile(r"(?i)(?:\.(?:keystore|jks|p12|pem|apk|aab|log|bak)|/(?:keystore|local)\.properties|/\.env[^/]*)$")
DEFAULT_TERMS = Path.home() / ".config/lock-in/private-terms.txt"


def git(*args, data=None):
    return subprocess.run(["git", *args], input=data, capture_output=True, check=True).stdout


def load_rules(generic_only):
    rules = dict(GENERIC)
    if not generic_only:
        path = Path(os.environ.get("LOCKIN_PRIVATE_TERMS", DEFAULT_TERMS))
        if not path.is_file():
            raise RuntimeError("private terms list not found; use --generic-only if you are not the owner")
        for line in path.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                name, pattern = line.split(" = ", 1)
                rules[name.strip()] = pattern.strip()
        if len(rules) == len(GENERIC):
            raise RuntimeError("private terms list is empty")
    return {name: re.compile(pattern) for name, pattern in rules.items()}


def scan(rules, where, text):
    return [(name, f"{where}:{text.count(chr(10), 0, m.start()) + 1}") for name, rx in rules.items() for m in rx.finditer(text)]


def scan_name(rules, where, path):
    found = [("forbidden-file", f"{where}{path}")] if FORBIDDEN_NAMES.search("/" + path) else []
    return found + [(name, f"{where}{path} (file name)") for name, rx in rules.items() if rx.search(path)]


def working_tree(rules):
    found, count = [], 0
    for path in filter(None, git("ls-files", "-coz", "--exclude-standard").decode().split("\0")):
        if not os.path.isfile(path):
            continue
        count += 1
        found += scan_name(rules, "", path) + scan(rules, path, Path(path).read_bytes().decode("utf-8", "replace"))
    return found, count


def history(rules, refs):
    found, names = [], {}
    commits = git("rev-list", *refs).decode().split()
    for commit in commits:
        meta = git("log", "-1", "--format=%an <%ae>%n%cn <%ce>%n%B", commit).decode("utf-8", "replace")
        found += scan(rules, f"commit {commit[:9]}", meta)
    for line in git("rev-list", "--objects", *refs).decode("utf-8", "replace").splitlines():
        sha, _, path = line.partition(" ")
        if path:
            names[sha] = path
    # `rev-list --objects` names each blob once, so renamed copies are listed from the diffs.
    for path in set(filter(None, git("log", "-m", "--format=", "--name-only", "-z", *refs).decode("utf-8", "replace").split("\0"))):
        found += scan_name(rules, "history: ", path.strip("\n"))
    raw = git("cat-file", "--batch", data="\n".join(names).encode() + b"\n")
    position = 0
    while position < len(raw):
        end = raw.index(b"\n", position)
        sha, kind, size = raw[position:end].decode().split()
        body = raw[end + 1:end + 1 + int(size)]
        position = end + 2 + int(size)
        if kind == "blob":
            found += scan(rules, f"history {sha[:9]} {names[sha]}", body.decode("utf-8", "replace"))
    return found, len(commits)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("refs", nargs="*", default=["HEAD"], help="refs whose whole history is scanned (default: HEAD)")
    parser.add_argument("--files-only", action="store_true", help="skip the history")
    parser.add_argument("--generic-only", action="store_true", help="run without the owner's private list")
    args = parser.parse_args()
    try:
        os.chdir(git("rev-parse", "--show-toplevel").decode().strip())
        rules = load_rules(args.generic_only)
        found, files = working_tree(rules)
        commits = 0
        if not args.files_only:
            more, commits = history(rules, args.refs)
            found += more
    except (RuntimeError, ValueError, re.error, subprocess.CalledProcessError) as error:
        print(f"NOT VERIFIED: {error}")
        return 2
    for name, where in sorted(set(found)):
        print(f"FOUND {name}: {where}")
    print(f"{'FAIL' if found else 'CLEAN'}: {len(set(found))} findings, {files} files, {commits} commits, {len(rules)} rules")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
