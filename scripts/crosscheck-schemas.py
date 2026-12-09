#!/usr/bin/env python3
"""Independent cross-check of the gateway vectors against the published JSON Schemas.
The gateway validators are hand-written TypeScript; this uses a different implementation (python jsonschema)
so a mistake in one is unlikely to be repeated in the other.  Needs: pip install jsonschema"""
import json, pathlib, sys
from jsonschema import Draft202012Validator

root = pathlib.Path(__file__).resolve().parent.parent
load = lambda p: json.loads((root / p).read_text(encoding="utf-8"))
bad = 0
def check(ok, msg):
    global bad
    if not ok: bad += 1; print("FAIL", msg)

# 1. every tool schema is itself a valid schema
tool_validators = {}
for f in sorted((root / "spec/tools").glob("*.json")):
    s = json.loads(f.read_text(encoding="utf-8"))
    Draft202012Validator.check_schema(s)
    tool_validators[s["title"]] = Draft202012Validator(s)

# 2. tool vectors: schemaValid must match what the JSON Schema says
n = 0
for c in load("spec/vectors/tools.json")["cases"]:
    v = tool_validators.get(c["tool"])
    if v is None:
        check(c["schemaValid"] is None, f"tool vector '{c['name']}' has no schema but schemaValid={c['schemaValid']}")
        continue
    n += 1
    check(v.is_valid(c["args"]) == c["schemaValid"], f"tool vector '{c['name']}': schema says {v.is_valid(c['args'])}, vector says {c['schemaValid']}")
    check(not (c["valid"] and not c["schemaValid"]), f"tool vector '{c['name']}': valid but not schema valid")

# 3. block vectors: every expected output must satisfy the blocks schema (plus the row and series length rules
#    that JSON Schema cannot express), and the schema must reject obviously broken blocks
bs = json.loads((root / "spec/blocks/schema.json").read_text(encoding="utf-8"))
Draft202012Validator.check_schema(bs)
bv = Draft202012Validator(bs)
m = 0
for c in load("spec/vectors/blocks.json")["cases"]:
    if not c["ok"]:
        check(c["blocks"] == [], f"block vector '{c['name']}' failed but lists blocks"); continue
    m += 1
    errs = list(bv.iter_errors({"blocks": c["blocks"]}))
    check(not errs, f"block vector '{c['name']}' output violates the schema: {errs[0].message[:100] if errs else ''}")
    for b in c["blocks"]:
        if b["type"] in ("compare", "table"):
            check(all(len(r) == len(b["columns"]) for r in b["rows"]), f"block vector '{c['name']}': ragged rows in expected output")
        if b["type"] == "chart":
            check(all(len(s["values"]) == len(b["xLabels"]) for s in b["series"]), f"block vector '{c['name']}': series length mismatch in expected output")
        if b["type"] == "proposal":
            tv = tool_validators[b["tool"]]
            check(tv.is_valid(b["args"]), f"block vector '{c['name']}': proposal args violate the tool schema")
for broken in ({"type": "paragraph"}, {"type": "paragraph", "text": ""}, {"type": "steps", "items": []}, {"type": "proposal", "id": "p1", "tool": "email.send", "args": {}, "summary": "x", "needsApproval": True},
               {"type": "proposal", "id": "p1", "tool": "reminder.create", "args": {}, "summary": "x", "needsApproval": False}, {"type": "video"}):
    check(not bv.is_valid({"blocks": [broken]}), f"schema accepted a broken block {broken}")
print(f"checked {n} tool vectors and {m} block vectors against the schemas; failures: {bad}")
sys.exit(1 if bad else 0)
