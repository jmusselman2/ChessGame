"""Writes each module's test counts to the log and to the GitHub job summary.

Reads the JUnit XML that Gradle leaves in each module's build/test-results. A module named here
but without a single test result fails this script, so that a job cannot look green when its tests
did not run. Failing tests do not: they have already failed the build.

Usage, from the repository root:  python3 scripts/ci/test_counts.py server chess-core
"""

import os
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

# Modules whose folder is not their name (settings.gradle.kts).
FOLDERS = {"chess-app": "chess-app/app"}
COUNTS = ("tests", "failures", "errors", "skipped")


def count(module):
    """The module's totals, and whether every result file could be read."""
    totals = dict.fromkeys(COUNTS, 0)
    readable = True
    results = Path(FOLDERS.get(module, module), "build", "test-results")
    for file in sorted(results.glob("**/TEST-*.xml")):
        try:
            suite = ET.parse(file).getroot()
        except ET.ParseError as error:
            print(f"::error::{file} is not readable: {error}")
            readable = False
            continue
        for name in COUNTS:
            totals[name] += int(suite.get(name, 0))
    return totals, readable


def main(modules):
    if not modules:
        sys.exit("Name at least one module.")

    print(f"{'module':<12}" + "".join(f"{name:>10}" for name in COUNTS))
    summary = ["| Module | Tests | Failures | Errors | Skipped |", "| --- | ---: | ---: | ---: | ---: |"]
    ok = True
    for module in modules:
        totals, readable = count(module)
        print(f"{module:<12}" + "".join(f"{totals[name]:>10}" for name in COUNTS))
        summary.append(f"| {module} | " + " | ".join(str(totals[name]) for name in COUNTS) + " |")
        if totals["tests"] == 0:
            print(f"::error::{module} has no test results.")
            summary[-1] = f"| {module} | **no results** | | | |"
        ok = ok and readable and totals["tests"] > 0

    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write("\n".join(summary) + "\n")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
