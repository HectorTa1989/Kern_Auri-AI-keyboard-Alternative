// Reference implementation of spec/redline/README.md. Used to freeze vectors and cross-check Kotlin and Swift.
const seg = new Intl.Segmenter("en", { granularity: "grapheme" });
const inR = (c, lo, hi) => c >= lo && c <= hi;
const isCjk = (c) => inR(c, 0x3400, 0x4dbf) || inR(c, 0x4e00, 0x9fff) || inR(c, 0xf900, 0xfaff) || inR(c, 0x20000, 0x2a6df) || inR(c, 0x3040, 0x30ff);
const isSpace = (c) => inR(c, 9, 13) || c === 0x20 || c === 0x85 || c === 0xa0 || c === 0x1680 || inR(c, 0x2000, 0x200a) || c === 0x2028 || c === 0x2029 || c === 0x202f || c === 0x205f || c === 0x3000;
const isWord = (s) => /^[\p{L}\p{N}\p{M}]/u.test(s);
const JOINERS = new Set(["'", "\u2019", "-"]);

function classify(cluster) {
  const cp = cluster.codePointAt(0);
  if (isCjk(cp)) return "cjk";
  if (isSpace(cp)) return "space";
  if (isWord(cluster)) return "word";
  return "other";
}

export function tokenize(text) {
  const clusters = [...seg.segment(text.normalize("NFC"))].map((s) => s.segment);
  const tokens = [];
  let cur = null; // {text, cls}
  const flush = () => { if (cur) { tokens.push(cur.text); cur = null; } };
  for (let k = 0; k < clusters.length; k++) {
    const c = clusters[k];
    const cls = classify(c);
    if (cls === "cjk" || cls === "other") {
      if (JOINERS.has(c) && cur && cur.cls === "word" && cur.lastWord && k + 1 < clusters.length && classify(clusters[k + 1]) === "word") {
        cur.text += c; cur.lastWord = false; continue;
      }
      flush(); tokens.push(c); continue;
    }
    if (cur && cur.cls === cls) { cur.text += c; cur.lastWord = cls === "word"; }
    else { flush(); cur = { text: c, cls, lastWord: cls === "word" }; }
  }
  flush();
  return tokens;
}

export const isSpaceToken = (t) => classify(t) === "space";

export function diffOps(a, b) {
  const n = a.length, m = b.length;
  const L = Array.from({ length: n + 1 }, () => new Int32Array(m + 1));
  for (let i = n - 1; i >= 0; i--) for (let j = m - 1; j >= 0; j--)
    L[i][j] = a[i] === b[j] ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1]);
  const ops = []; let i = 0, j = 0;
  while (i < n && j < m) {
    if (a[i] === b[j]) { ops.push(["eq", a[i]]); i++; j++; }
    else if (L[i + 1][j] >= L[i][j + 1]) { ops.push(["del", a[i]]); i++; }
    else { ops.push(["ins", b[j]]); j++; }
  }
  while (i < n) ops.push(["del", a[i++]]);
  while (j < m) ops.push(["ins", b[j++]]);
  return ops;
}

export function redline(original, revised) {
  const a = tokenize(original), b = tokenize(revised);
  const ops = diffOps(a, b);
  const runs = []; let oi = 0, run = null;
  for (const [t, tok] of ops) {
    if (t === "eq") { run = null; oi++; continue; }
    if (!run) { run = { at: oi, del: [], ins: [] }; runs.push(run); }
    if (t === "del") { run.del.push(tok); oi++; } else run.ins.push(tok);
  }
  const hunks = [];
  for (const r of runs) {
    const last = hunks[hunks.length - 1];
    if (last) {
      const gapStart = last.at + last.delCount, gap = a.slice(gapStart, r.at);
      if (gap.length === 1 && isSpaceToken(gap[0])) {
        last.del += gap[0] + r.del.join(""); last.ins += gap[0] + r.ins.join(""); last.delCount += 1 + r.del.length; continue;
      }
    }
    hunks.push({ at: r.at, delCount: r.del.length, del: r.del.join(""), ins: r.ins.join("") });
  }
  const nonSpace = (xs) => xs.filter((t) => !isSpaceToken(t)).length;
  const changed = ops.filter(([t, tok]) => t !== "eq" && !isSpaceToken(tok)).length;
  const total = nonSpace(a) + nonSpace(b);
  const heavy = nonSpace(a) > 0 && nonSpace(b) > 0 && Math.max(nonSpace(a), nonSpace(b)) >= 4 && changed * 2 > total;
  return { hunks, heavy };
}

export function apply(original, hunks, accepted) {
  const toks = tokenize(original); let out = "", pos = 0;
  hunks.forEach((h, k) => {
    out += toks.slice(pos, h.at).join("");
    out += accepted.has(k) ? h.ins : h.del;
    pos = h.at + h.delCount;
  });
  return out + toks.slice(pos).join("");
}
