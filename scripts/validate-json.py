#!/usr/bin/env python3
"""Fail if any JSON file under spec/ does not parse. Schema checks for specific files live in the workflows."""
import json, pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
bad = 0
for p in sorted((root / "spec").rglob("*.json")):
    try:
        json.loads(p.read_text(encoding="utf-8"))
    except Exception as e:  # noqa: BLE001
        print(f"INVALID {p.relative_to(root)}: {e}"); bad += 1
print(f"checked {len(list((root / 'spec').rglob('*.json')))} json files, {bad} invalid")
sys.exit(1 if bad else 0)
