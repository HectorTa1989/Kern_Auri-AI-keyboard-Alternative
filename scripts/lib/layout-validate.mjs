// Validation rules for spec/layouts/*.json. Returns a list of error strings (empty means valid).
const KEY_TYPES = new Set(["char", "shift", "backspace", "space", "returnKey", "nextKeyboard", "layer", "spacer"]);
const EPS = 1e-9;

export function validateLayout(doc) {
  const e = [];
  const err = (m) => e.push(m);
  if (typeof doc?.id !== "string" || !doc.id) err("id must be a non-empty string");
  if (!["text", "pad"].includes(doc?.kind)) err("kind must be text or pad");
  if (!(doc?.width > 0)) err("width must be positive");
  const layers = doc?.layers;
  if (!layers || typeof layers !== "object" || Object.keys(layers).length === 0) { err("layers must be a non-empty object"); return e; }
  for (const [lid, rows] of Object.entries(layers)) {
    if (!Array.isArray(rows) || rows.length === 0) { err(`layer ${lid}: rows must be a non-empty array`); continue; }
    const seen = new Set(); const counts = {};
    rows.forEach((row, r) => {
      if (!Array.isArray(row.keys) || row.keys.length === 0) { err(`layer ${lid} row ${r}: keys must be a non-empty array`); return; }
      let w = 2 * (row.inset ?? 0);
      for (const k of row.keys) {
        if (!KEY_TYPES.has(k.type)) { err(`layer ${lid} row ${r}: unknown key type ${k.type}`); continue; }
        const kw = k.width ?? 1;
        if (!(kw > 0)) err(`layer ${lid} row ${r}: width must be positive`);
        w += kw; counts[k.type] = (counts[k.type] ?? 0) + 1;
        if (k.type === "char") {
          if (typeof k.c !== "string" || !k.c) err(`layer ${lid} row ${r}: char key needs c`);
          else if (seen.has(k.c)) err(`layer ${lid}: duplicate char ${k.c}`); else seen.add(k.c);
          if (k.alternates && !(Array.isArray(k.alternates) && k.alternates.every((a) => typeof a === "string" && a))) err(`layer ${lid}: alternates must be non-empty strings`);
        }
        if (k.type === "layer") {
          if (!layers[k.to]) err(`layer ${lid}: layer key points to missing layer ${k.to}`);
          if (typeof k.label !== "string" || !k.label) err(`layer ${lid}: layer key needs a label`);
        }
      }
      if (w > doc.width + EPS) err(`layer ${lid} row ${r}: width ${w} exceeds ${doc.width}`);
    });
    if (!counts.backspace) err(`layer ${lid}: needs a backspace key`);
    if (doc.kind === "text") for (const need of ["space", "returnKey", "nextKeyboard"]) if (!counts[need]) err(`layer ${lid}: text layouts need a ${need} key`);
  }
  return e;
}

const PAD_ONLY = { ios: ["numberPad", "phonePad", "decimalPad", "asciiCapableNumberPad"], android: ["number", "numberDecimal", "phone"] };
const REQUIRED = {
  ios: ["default", "asciiCapable", "numbersAndPunctuation", "URL", "numberPad", "phonePad", "namePhonePad", "emailAddress", "decimalPad", "twitter", "webSearch", "asciiCapableNumberPad"],
  android: ["text", "textEmailAddress", "textUri", "number", "numberDecimal", "phone", "datetime"],
};

export function validateKeyboardTypes(types, layouts) {
  const e = [];
  for (const platform of ["ios", "android"]) {
    const map = types[platform] ?? {};
    for (const k of REQUIRED[platform]) if (!map[k]) e.push(`${platform}.${k} is missing`);
    for (const [k, target] of Object.entries(map)) {
      const [lid, layer] = String(target).split("/");
      const layout = layouts[lid];
      if (!layout) { e.push(`${platform}.${k}: unknown layout ${lid}`); continue; }
      if (!layout.layers[layer]) e.push(`${platform}.${k}: unknown layer ${layer} in ${lid}`);
      if (PAD_ONLY[platform].includes(k) && layout.kind !== "pad") e.push(`${platform}.${k} must map to a pad layout`);
    }
  }
  return e;
}
