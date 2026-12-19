#!/usr/bin/env python3
"""Fails a pull request whose body does not follow .github/pull_request_template.md.

The body is the template filled in: the same section headings, one checked Type of
Change, the validation statement (or an N/A justification), and every mandatory
checkbox checked or marked N/A. The attestations that can only be true at merge time
(multi-skill review, Copilot threads, CI green) are left to the reviewer.
"""

import os
import re
import sys

REQUIRED_SECTIONS = [
    "## Summary of Changes",
    "## Type of Change",
    "## Validation Receipt",
    "## Mandatory PR Regression Suite Checklist",
    "## Bugfix Evidence",
    "## Security, Review & Merge Hygiene",
]

MIN_SUMMARY_CHARS = 40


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


def validate(body: str) -> list[str]:
    errors: list[str] = []
    if not body.strip():
        return ["the pull request body is empty"]

    for heading in REQUIRED_SECTIONS:
        if heading not in body:
            errors.append(f"missing section {heading!r}")

    summary = without_comments(section(body, "## Summary of Changes") or "").strip()
    if len(summary) < MIN_SUMMARY_CHARS:
        errors.append(
            "Summary of Changes is empty: describe the change and its motivation"
        )

    if not re.search(
        r"^- \[x\]", section(body, "## Type of Change") or "", re.MULTILINE
    ):
        errors.append("Type of Change needs at least one checked box")

    receipt = section(body, "## Validation Receipt") or ""
    if "N/A" not in receipt and not re.search(
        r"validated on palakpsheth/lissen-android-smart.*pr_check\.sh \(7/7 PASS\)",
        receipt,
        re.DOTALL,
    ):
        errors.append(
            "Validation Receipt needs the validation statement "
            "(`validated on palakpsheth/lissen-android-smart ... bash scripts/pr_check.sh (7/7 PASS)`) "
            "or an N/A justification",
        )

    checklist = section(body, "## Mandatory PR Regression Suite Checklist") or ""
    for stage in range(1, 8):
        line = next(
            (
                l
                for l in checklist.splitlines()
                if re.match(rf"- \[[ x]\] \*\*Stage {stage}\b", l)
            ),
            None,
        )
        if line is None:
            errors.append(f"Stage {stage} checkbox is missing")
        elif not line.startswith("- [x]") and "N/A" not in line:
            errors.append(
                f"Stage {stage} is neither checked nor marked N/A with a justification"
            )

    for line in (section(body, "## Bugfix Evidence") or "").splitlines():
        if line.startswith("- [ ]") and "N/A" not in line:
            errors.append(f"Bugfix Evidence box unchecked: {line[:90]}")

    hygiene = section(body, "## Security, Review & Merge Hygiene") or ""
    if not re.search(r"^- \[x\] Zero `Co-Authored-By`", hygiene, re.MULTILINE):
        errors.append("the zero Co-Authored-By attestation must be checked")

    return errors


def main() -> int:
    errors = validate(os.environ.get("PR_BODY", ""))
    if not errors:
        print("PR template check passed")
        return 0
    print("PR template check failed:", file=sys.stderr)
    for error in errors:
        print(f"- {error}", file=sys.stderr)
    print(
        "\nFill every section of .github/pull_request_template.md (docs-only PRs may mark "
        "build/emulator boxes N/A with a one-line justification). The skip-pr-template-check "
        "label only covers exceptional cases.",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    sys.exit(main())
