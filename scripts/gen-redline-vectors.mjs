import { writeFileSync } from "node:fs";
import { tokenize, redline, apply } from "./redline-reference.mjs";

const tokenCases = [
  ["two words", "hello world"], ["contraction", "don't stop"], ["hyphenated word", "e-mail me"],
  ["spaced hyphen is not a joiner", "well - done"], ["trailing full stop", "end."], ["comma between letters", "a,b"],
  ["space runs merge", "two  spaces"], ["tab and newline", "tab\tnew\nline"], ["digits and a decimal point", "x2 3.5"],
  ["Han characters are single tokens", "日本語"], ["kana are single tokens", "ひらがなカタカナ"], ["Hangul syllables form a word", "한국어"],
  ["decomposed Vietnamese is normalised first", "xin cha\u0300o"], ["emoji after a word", "hi 😀!"],
  ["ZWJ family is one token", "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"], ["Arabic words", "مرحبا بك"],
  ["quotes at the edges are not joiners", "'quoted'"], ["curly apostrophe joins", "don\u2019t"], ["empty string", ""],
  ["repeated punctuation", "..."], ["no-break space is a space", "a\u00A0b"], ["chained hyphens", "co-op-erate"],
  ["latin then Han", "abc日本"],
];
writeFileSync("spec/vectors/redline-tokenize.json", JSON.stringify({
  description: "Tokenizer vectors. See spec/redline/README.md section 2. Expected values come from scripts/redline-reference.mjs and were reviewed by hand.",
  cases: tokenCases.map(([name, text]) => ({ name, text, tokens: tokenize(text) })),
}, null, 1));

const diffCases = [
  ["identical", "Hello world", "Hello world"],
  ["capitalise a lone i", "hey sara, i wanted to follow up", "hey sara, I wanted to follow up"],
  ["duplicate word removed", "on the the proposal", "on the proposal"],
  ["word appended", "I wanted to follow up", "I wanted to follow up now"],
  ["word removed at the start", "well I wanted", "I wanted"],
  ["transposed letters", "teh meeting", "the meeting"],
  ["punctuation added", "Thanks", "Thanks!"],
  ["word replaced", "send the file today", "send the document today"],
  ["three separate fixes", "i think teh plan is god", "I think the plan is good"],
  ["adjacent changes merge across one space", "very bad idea", "really good idea"],
  ["full rewrite is heavy", "Can you send me the file", "Please forward the document when ready"],
  ["empty original", "", "Hello"],
  ["empty revised", "Hello", ""],
  ["both empty", "", ""],
  ["double space to single", "a  b", "a b"],
  ["trailing newline added", "line one", "line one\n"],
  ["Han replacement", "我喜欢苹果", "我喜欢香蕉"],
  ["kana sentence single character", "私は学生です", "私は先生です"],
  ["emoji appended", "great job", "great job 👍"],
  ["ZWJ emoji replaced", "family \uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67 time", "family \uD83D\uDC6A time"],
  ["NFD and NFC are identical after normalising", "xin cha\u0300o", "xin ch\u00E0o"],
  ["Vietnamese accents restored", "toi la nguoi Viet Nam", "tôi là người Việt Nam"],
  ["Arabic word replaced", "مرحبا بالعالم", "مرحبا بكم"],
  ["apostrophe restored", "dont stop", "don't stop"],
  ["hyphen joins words", "e mail me", "e-mail me"],
  ["swapped words", "red blue", "blue red"],
  ["word inserted in the middle", "a c", "a b c"],
  ["two edits in one sentence", "We are happy to announce that the new office will open in March", "We are excited to announce that the new office will open in April"],
  ["case change only", "hello", "Hello"],
  ["number changed", "meet at 5pm", "meet at 6pm"],
  ["sentence appended", "Thanks for your help.", "Thanks for your help. Let me know if you need anything."],
  ["straight to curly quotes", 'He said "hi"', "He said \u201Chi\u201D"],
];
const out = diffCases.map(([name, original, revised]) => {
  const { hunks, heavy } = redline(original, revised);
  const all = new Set(hunks.map((_, i) => i));
  if (apply(original, hunks, all) !== revised.normalize("NFC")) throw new Error("round trip (accept all) failed: " + name);
  if (apply(original, hunks, new Set()) !== original.normalize("NFC")) throw new Error("round trip (reject all) failed: " + name);
  return { name, original, revised, hunks, heavy };
});
writeFileSync("spec/vectors/redline-diff.json", JSON.stringify({
  description: "Diff and hunk vectors. See spec/redline/README.md sections 3 to 6. Expected values come from scripts/redline-reference.mjs and were reviewed by hand. Every case also satisfies the apply invariants.",
  cases: out,
}, null, 1));
console.log(`tokenize cases: ${tokenCases.length}, diff cases: ${out.length}`);
for (const c of out) console.log(`${c.heavy ? "HEAVY " : "      "}${c.name}\n        ${JSON.stringify(c.hunks)}`);
console.log("\nTOKENS");
for (const c of tokenCases) console.log(`${c[0]}: ${JSON.stringify(tokenize(c[1]))}`);
