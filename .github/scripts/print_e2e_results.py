"""Prints one PASS, FAIL or SKIP line for every instrumentation test of the last connected run."""

import glob
import sys
import xml.etree.ElementTree as ElementTree

RESULTS = "*/build/outputs/androidTest-results/connected/**/TEST-*.xml"


def main() -> int:
    totals = {"PASS": 0, "FAIL": 0, "SKIP": 0}
    for path in sorted(glob.glob(RESULTS, recursive=True)):
        for case in ElementTree.parse(path).getroot().iter("testcase"):
            failure = case.find("failure")
            if failure is None:
                failure = case.find("error")
            status = "FAIL" if failure is not None else "SKIP" if case.find("skipped") is not None else "PASS"
            totals[status] += 1
            class_name = case.get("classname", "").rsplit(".", 1)[-1]
            print(f"{status}  {class_name}.{case.get('name')}  ({case.get('time')}s)")
            if failure is not None:
                print("      " + "\n      ".join((failure.text or "").strip().splitlines()[:12]))
    print(", ".join(f"{count} {status}" for status, count in totals.items()))
    return 0 if totals["PASS"] and not totals["FAIL"] else 1


if __name__ == "__main__":
    sys.exit(main())
