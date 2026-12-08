#!/usr/bin/env node
// WCAG 2.x contrast ratios for token pairs. Fails if a pair that must meet a threshold does not.
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const t = JSON.parse(readFileSync(join(root, "spec/tokens/tokens.json"), "utf8")).color;
const lin = (v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; };
const lum = (h) => { const n = parseInt(h.slice(1), 16); return 0.2126 * lin(n >> 16) + 0.7152 * lin((n >> 8) & 255) + 0.0722 * lin(n & 255); };
const ratio = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
// [foreground, background, minimum, why]
const rules = [
  ["key", "stock", 7.0, "body text"],
  ["key", "yellow", 7.0, "text on approval highlight"],
  ["magenta", "stock", 4.5, "magenta text, small marks"],
  ["cyan", "stock", 3.0, "cyan bars and underlines (non-text UI, 3:1)"],
];
let bad = 0;
for (const mode of ["light", "dark"]) for (const [fg, bg, min, why] of rules) {
  if (mode === "dark" && bg === "yellow") continue; // approval highlight keeps its own light-on-dark pairing below
  const r = ratio(t[fg][mode], t[bg][mode]);
  const ok = r >= min; if (!ok) bad++;
  console.log(`${mode.padEnd(5)} ${fg.padEnd(8)} on ${bg.padEnd(6)} ${r.toFixed(2).padStart(6)}:1  need ${min}:1  ${ok ? "ok  " : "FAIL"}  ${why}`);
}
{ // dark mode: key (light) is not used on yellow; the slip uses dark key text on yellow
  const r = ratio(t.key.light, t.yellow.dark); const ok = r >= 7; if (!ok) bad++;
  console.log(`dark  key.light on yellow.dark ${r.toFixed(2).padStart(6)}:1  need 7:1  ${ok ? "ok  " : "FAIL"}  slip text in dark mode`);
}
process.exit(bad ? 1 : 0);
