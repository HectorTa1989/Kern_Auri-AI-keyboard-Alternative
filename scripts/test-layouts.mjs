#!/usr/bin/env node
// Runs the validator vectors, then validates every real layout and the keyboard-type map.
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { validateLayout, validateKeyboardTypes } from "./lib/layout-validate.mjs";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const read = (p) => JSON.parse(readFileSync(join(root, p), "utf8"));
let bad = 0;
const check = (ok, msg) => { console.log(`${ok ? "ok  " : "FAIL"} ${msg}`); if (!ok) bad++; };

for (const c of read("spec/vectors/layout-validate.json").cases) {
  const errors = validateLayout(c.layout);
  check((errors.length === 0) === c.valid, `vector: ${c.name}${errors.length ? "  [" + errors[0] + "]" : ""}`);
}
const layouts = {};
for (const f of readdirSync(join(root, "spec/layouts")).filter((f) => f.endsWith(".json") && f !== "keyboard-types.json")) {
  const doc = read(`spec/layouts/${f}`); layouts[doc.id] = doc;
  const errors = validateLayout(doc);
  check(errors.length === 0, `layout ${f}${errors.length ? ": " + errors.join("; ") : ""}`);
}
const typeErrors = validateKeyboardTypes(read("spec/layouts/keyboard-types.json"), layouts);
check(typeErrors.length === 0, `keyboard-types${typeErrors.length ? ": " + typeErrors.join("; ") : ""}`);
process.exit(bad ? 1 : 0);
