#!/usr/bin/env python3
"""Fails a pull request whose body does not follow .github/pull_request_template.md.

The template file is the source of truth: every heading it declares must appear in the
body and every checkbox it declares must be checked or carry a justified N/A. The
exceptions are the boxes that can only be true at merge time (review, Copilot threads,
CI) and the sections whose boxes are alternatives rather than requirements (Type of
Change, Reproduction), where one checked entry is enough.
"""

import os
import re
import sys
from pathlib import Path

TEMPLATE_PATH = Path(".github/pull_request_template.md")
MERGE_TIME_MARKERS = (
    "Multi-skill review",
    "copilot-pull-request-reviewer",
    "CI check-runs green",
)
ALTERNATIVE_SECTIONS = ("## Type of Change", "## Reproduction")
JUSTIFIED_NA = re.compile(r"N/A\s*[-:]\s*\S", re.IGNORECASE)
CHECKBOX = re.compile(r"^- \[([ x])\] (.*)$")
MIN_SUMMARY_CHARS = 40
# the label prefix that identifies a template checkbox in the body
KEY_CHARS = 40


def headings(text: str) -> list[str]:
    return [line.strip() for line in text.splitlines() if line.startswith("## ")]


def section(
    body: str,
    heading: str,
) -> str | None:
    start = body.find(heading)
    if start < 0:
        return None
    start += len(heading)
    following = re.search(r"^## ", body[start:], re.MULTILINE)
    return body[start : start + following.start()] if following else body[start:]


def without_comments(text: str) -> str:
    return re.sub(r"<!--.*?-->", "", text, flags=re.DOTALL)


def template_checkboxes(template: str) -> list[tuple[str, str]]:
    """Every checkbox of the template paired with the section it belongs to."""
    boxes: list[tuple[str, str]] = []
    current = ""
    for line in template.splitlines():
        if line.startswith("## "):
            current = line.strip()
        match = CHECKBOX.match(line.strip())
        if match:
            boxes.append((current, match.group(2)))
    return boxes


def validate(
    body: str,
    template: str,
) -> list[str]:
    errors: list[str] = []
    if not body.strip():
        return ["the pull request body is empty"]

    for heading in headings(template):
        if heading not in body:
            errors.append(f"missing section {heading!r}")

    summary = without_comments(section(body, "## Summary of Changes") or "").strip()
    if len(summary) < MIN_SUMMARY_CHARS:
        errors.append(
            "Summary of Changes is empty: describe the change and its motivation"
        )

    receipt = section(body, "## Validation Receipt") or ""
    if not JUSTIFIED_NA.search(receipt) and not re.search(
        r"validated on palakpsheth/lissen-android-smart.*pr_check\.sh \(7/7 PASS\)",
        receipt,
        re.DOTALL,
    ):
        errors.append(
            "Validation Receipt needs the validation statement "
            "(`validated on palakpsheth/lissen-android-smart ... bash scripts/pr_check.sh (7/7 PASS)`) "
            "or an explicit `N/A - <justification>`",
        )

    body_lines = body.splitlines()
    boxes: dict[str, list[str]] = {}
    for section_name, label in template_checkboxes(template):
        boxes.setdefault(section_name, []).append(label)

    for section_name, labels in boxes.items():
        if any(section_name.startswith(name) for name in ALTERNATIVE_SECTIONS):
            if not any(
                line.startswith("- [x]")
                for label in labels
                for line in body_lines
                if label[:KEY_CHARS] in line
            ):
                errors.append(f"{section_name}: check at least one option")
            continue
        for label in labels:
            if any(marker in label for marker in MERGE_TIME_MARKERS):
                continue
            candidates = [line for line in body_lines if label[:KEY_CHARS] in line]
            if not candidates:
                errors.append(f"{section_name}: missing checkbox {label[:70]!r}")
            elif not any(
                line.startswith("- [x]") or JUSTIFIED_NA.search(line)
                for line in candidates
            ):
                errors.append(
                    f"{section_name}: unchecked and no justified N/A {label[:70]!r}"
                )

    screenshots = section(body, "## Screenshots")
    if "## Screenshots" in template and screenshots is not None:
        if (
            "![" not in screenshots
            and "http" not in screenshots
            and not JUSTIFIED_NA.search(screenshots)
        ):
            errors.append(
                "Screenshots: attach or link the images, or write `N/A - <justification>`"
            )

    return errors


def main() -> int:
    template = TEMPLATE_PATH.read_text(encoding="utf-8")
    errors = validate(os.environ.get("PR_BODY", ""), template)
    if not errors:
        print("PR template check passed")
        return 0
    print("PR template check failed:", file=sys.stderr)
    for error in errors:
        print(f"- {error}", file=sys.stderr)
    print(
        "\nFill every section of .github/pull_request_template.md; build/emulator boxes may be "
        "marked `N/A - <justification>`. The skip-pr-template-check label only covers exceptional cases.",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())
