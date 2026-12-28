"""Prints one PASS, FAIL, SKIP or MISSING line for every instrumentation test of the last connected run.

Exits with 1 unless every test found in the sources ran and none failed: a lost emulator connection
can end in a successful Gradle build that ran no test at all.
"""

import glob
import re
import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

RESULTS = "*/build/outputs/androidTest-results/connected/**/TEST-*.xml"
SOURCES = "*/src/androidTest/**/*Test.kt"
TEST_FUNCTION = re.compile(r"@Test\b[^\n]*\s+(?:@[^\n]*\s+)*fun\s+(\w+)")


def tests_in_sources() -> set[str]:
    return {
        f"{Path(path).stem}.{name}"
        for path in glob.glob(SOURCES, recursive=True)
        for name in TEST_FUNCTION.findall(Path(path).read_text(encoding="utf-8"))
    }


def main() -> int:
    totals = {"PASS": 0, "FAIL": 0, "SKIP": 0, "MISSING": 0}
    missing = tests_in_sources()
    for path in sorted(glob.glob(RESULTS, recursive=True)):
        for case in ElementTree.parse(path).getroot().iter("testcase"):
            failure = case.find("failure")
            if failure is None:
                failure = case.find("error")
            status = "FAIL" if failure is not None else "SKIP" if case.find("skipped") is not None else "PASS"
            totals[status] += 1
            test = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
            missing.discard(test)
            print(f"{status}  {test}  ({case.get('time')}s)")
            if failure is not None:
                print("      " + "\n      ".join((failure.text or "").strip().splitlines()[:12]))
    for test in sorted(missing):
        totals["MISSING"] += 1
        print(f"MISSING  {test}  (in the sources, but it did not run)")
    print(", ".join(f"{count} {status}" for status, count in totals.items()))
    return 0 if totals["PASS"] and not totals["FAIL"] and not totals["MISSING"] else 1


if __name__ == "__main__":
    sys.exit(main())
