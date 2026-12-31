#!/usr/bin/env python3
"""Fails when README.md promises something the repository does not have.

Offline checks: required sections, relative links, anchors, images (existence, alt text, size), documented Gradle
modules and scripts, leftovers and Spanish text. `--online` also requests every external link.
"""
import argparse
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SECTIONS = ["Screenshots", "Features", "Requirements", "Installation", "Getting started", "Tour", "The science",
            "Architecture", "Troubleshooting", "Privacy", "Testing", "Contributing", "License"]
MAX_IMAGE_BYTES = 5 * 1024 * 1024
MIN_IMAGES, MIN_GIFS = 5, 2
LEFTOVERS = re.compile(r"\b(?:TODO|FIXME|TBD|lorem|placeholder|coming soon)\b", re.I)
SPANISH = re.compile(r"[¿¡ñ]|\b(?:pantalla|ajustes|instalar|móvil|cuando|también|está|desde|aplicación|pausa)\b", re.I)


def slug(title):
    return re.sub(r"[^\w\- ]", "", title.strip().lower()).replace(" ", "-")


def check(root):
    readme = root / "README.md"
    text = readme.read_text(encoding="utf-8")
    code = "\n".join(re.findall(r"```.*?```", text, re.S))
    prose = re.sub(r"```.*?```", "", text, flags=re.S)
    errors = []
    titles = re.findall(r"^#{1,6} +(.+?) *$", prose, re.M)
    slugs = {slug(t) for t in titles}
    errors += [f"missing section: {s}" for s in SECTIONS if not any(t.lower().startswith(s.lower()) for t in titles)]
    images = re.findall(r"!\[([^\]]*)\]\(([^)\s]+)", prose)
    for tag in re.findall(r"<img\b[^>]*>", prose):
        attrs = dict(re.findall(r'(\w+)="([^"]*)"', tag))
        images.append((attrs.get("alt", ""), attrs.get("src", "")))
    local = [src for _, src in images if not src.startswith("http")]
    errors += [f"image without alt text: {src}" for alt, src in images if not alt.strip()]
    for src in local:
        path = root / src
        if not path.is_file():
            errors.append(f"image not found: {src}")
        elif path.stat().st_size > MAX_IMAGE_BYTES:
            errors.append(f"image over 5 MB: {src}")
    if len(set(local)) < MIN_IMAGES:
        errors.append(f"only {len(set(local))} images, expected {MIN_IMAGES}")
    if len({s for s in local if s.endswith(".gif")}) < MIN_GIFS:
        errors.append(f"fewer than {MIN_GIFS} GIFs")
    links = re.findall(r"(?<!!)\[[^\]]*\]\(([^)\s]+)", prose) + re.findall(r'href="([^"]+)"', prose)
    for link in links:
        if link.startswith("#"):
            if link[1:] not in slugs:
                errors.append(f"broken anchor: {link}")
        elif not link.startswith(("http", "mailto:")) and not (root / link.split("#")[0]).exists():
            errors.append(f"broken link: {link}")
    modules = set(re.findall(r'"(:[\w-]+)"', (root / "settings.gradle.kts").read_text(encoding="utf-8")))
    for module in set(re.findall(r"(?<![\w:])(:[a-z][\w-]*):[a-zA-Z]+", code)):
        if module not in modules:
            errors.append(f"unknown Gradle module: {module}")
    for script in set(re.findall(r"(?<![\w/])((?:tools|docs)/[\w./-]+\.(?:py|sh))", text)):
        if not (root / script).is_file():
            errors.append(f"script not found: {script}")
    errors += [f"leftover: {m}" for m in LEFTOVERS.findall(prose)]
    errors += [f"Spanish text: {m}" for m in sorted(set(SPANISH.findall(prose)))]
    return errors, sorted({u for u in links + [s for _, s in images] if u.startswith("http")})


def unreachable(url):
    request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (link checker)"})
    try:
        urllib.request.urlopen(request, timeout=15).close()
    except urllib.error.HTTPError as error:
        # Publishers answer 401/403/429 to scripts although the page exists.
        return None if error.code in (401, 403, 429) else f"{url} -> {error.code}"
    except OSError as error:
        return f"{url} -> {error}"
    return None


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--online", action="store_true")
    options = parser.parse_args()
    problems, urls = check(ROOT)
    if options.online:
        problems += filter(None, map(unreachable, urls))
    print("\n".join(problems + [f"{'FAIL' if problems else 'OK'}: {len(problems)} problems, {len(urls)} external links"]))
    sys.exit(1 if problems else 0)
