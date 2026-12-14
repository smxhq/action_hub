"""Write test counts to GitHub Actions and reject missing or skipped suites."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def engine():
    for report in sorted(Path("engine/build/test-results/test").glob("TEST-*.xml")):
        suite = ET.parse(report).getroot()
        total, failures, errors, skipped = (
            int(suite.attrib[key]) for key in ("tests", "failures", "errors", "skipped")
        )
        yield suite.attrib["name"], total, failures + errors, skipped


def device():
    log = Path("instrumentation.log").read_text()
    counts = re.findall(r"^INSTRUMENTATION_STATUS: numtests=(\d+)$", log, re.M)
    codes = re.findall(r"^INSTRUMENTATION_STATUS_CODE: (-?\d+)$", log, re.M)
    total = int(counts[0]) if counts else 0
    passed = codes.count("0")
    skipped = codes.count("-3") + codes.count("-4")
    if (not re.search(r"^INSTRUMENTATION_CODE: -1$", log, re.M)
            or f"OK ({total} tests)" not in log or passed != total
            or any(code not in {"0", "1"} for code in codes)):
        yield "AndroidJUnitRunner", total, max(0, total - passed - skipped), skipped
        raise SystemExit("Instrumentation failed, skipped tests or returned incomplete results.")
    yield "AndroidJUnitRunner", total, 0, 0


print("| Suite | Total | Failed or incomplete | Skipped |")
print("| --- | ---: | ---: | ---: |")
count = 0
failed = False
for name, tests, failures, skipped in {"device": device, "engine": engine}[sys.argv[1]]():
    print(f"| {name} | {tests} | {failures} | {skipped} |")
    count += tests
    failed |= bool(failures or skipped)
if not count or failed:
    raise SystemExit("Expected a nonempty test run with no failures or skips.")
