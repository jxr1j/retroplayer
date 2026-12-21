#!/usr/bin/env python3
"""Schreibt Testergebnisse als Hinweise und Tabelle in den GitHub-Lauf, damit man sie ohne Protokoll sieht."""
import os
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def escape(text: str) -> str:
    return text.replace("%", "%25").replace("\r", "").replace("\n", "%0A")


arguments = sys.argv[1:]
log = None
if "--log" in arguments:
    at = arguments.index("--log")
    log = Path(arguments[at + 1])
    del arguments[at:at + 2]

rows, failed = [], 0
for root in arguments:
    for file in sorted(Path(root).rglob("*.xml")):
        tree = ET.parse(file).getroot()
        for case in tree.iter("testcase"):
            problem = case.find("failure")
            if problem is None:
                problem = case.find("error")
            name = f"{case.get('classname', '').rsplit('.', 1)[-1]}: {case.get('name')}"
            rows.append(f"| {name} | {'✅' if problem is None else '❌'} |")
            if problem is not None:
                failed += 1
                detail = problem.get("message") or problem.text or ""
                print(f"::error title={escape(name)}::{escape(detail[:1200])}")
        # Lint
        for issue in tree.iter("issue"):
            if issue.get("severity") in ("Error", "Fatal"):
                location = issue.find("location")
                where = "" if location is None else f"{location.get('file', '').split('/app/')[-1]}:{location.get('line')}"
                failed += 1
                print(f"::error title=Lint {issue.get('id')}::{escape(where + ' ' + issue.get('message', ''))}")

if log and not rows:
    # Ohne Ergebnisse ist schon vor dem ersten Test etwas schiefgegangen. Der Grund steht am Ende des Protokolls.
    lines = log.read_text(errors="replace").splitlines() if log.exists() else ["Der Emulator ist nicht gestartet."]
    print(f"::error title=Kein Test gelaufen::{escape(chr(10).join(lines[-40:])[-3500:])}")

print(f"::notice title=Tests::{len(rows)} Tests, {failed} Fehler")
if summary := os.environ.get("GITHUB_STEP_SUMMARY"):
    with open(summary, "a", encoding="utf-8") as out:
        out.write("| Test | |\n|---|---|\n" + "\n".join(rows) + "\n")
