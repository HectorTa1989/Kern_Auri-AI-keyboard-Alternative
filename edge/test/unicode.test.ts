import { describe, expect, it } from "vitest";
import { SurrogateSafe } from "../src/unicode";
import { getToken, makeApp, post, readSse, transformBody } from "./helpers";

/** No lone surrogate halves. (String.prototype.isWellFormed exists at runtime but not in this TypeScript lib.) */
const wellFormed = (s: string) => !/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/.test(s);

describe("SurrogateSafe", () => {
  it("passes ordinary text through untouched", () => { const s = new SurrogateSafe(); expect(s.push("hello")).toBe("hello"); expect(s.push("")).toBe(""); expect(s.flush()).toBe(""); });
  it("holds back a first half and joins it to the next piece", () => {
    const s = new SurrogateSafe(); const emoji = "\u{1F44B}";
    expect(s.push("hi " + emoji.charAt(0))).toBe("hi "); expect(s.push(emoji.charAt(1) + " there")).toBe(emoji + " there");
  });
  it("handles a half arriving alone, repeatedly, and back to back emoji", () => {
    const s = new SurrogateSafe(); const a = "\u{1F600}", b = "\u{1F44B}";
    const out = [a.charAt(0), a.charAt(1), b.charAt(0), b.charAt(1)].map((p) => s.push(p)).join("") + s.flush();
    expect(out).toBe(a + b);
  });
  it("replaces a half that never completes", () => { const s = new SurrogateSafe(); expect(s.push("x\ud83d")).toBe("x"); expect(s.flush()).toBe("\ufffd"); expect(s.flush()).toBe(""); });
  it("never lets a lone low half cause trouble", () => { const s = new SurrogateSafe(); expect(s.push("\ude00")).toBe("\ude00"); });
});

describe("the stream never splits a character", () => {
  const text = "Xin ch\u00E0o \u{1F44B} \u65E5\u672C\u8A9E \u{1F468}\u200D\u{1F469}\u200D\u{1F467} caf\u00E9";
  it("every event is well formed and the pieces rejoin exactly, even one UTF-16 unit at a time", async () => {
    const { app } = makeApp({}, { respond: () => text, chunkSize: 1 });
    const res = await app.request("/v1/transform", post(transformBody(), await getToken(app)));
    const events = await readSse(res);
    const deltas = events.filter((e) => e.type === "delta");
    expect(deltas.length).toBeGreaterThan(5);
    for (const d of deltas) expect(wellFormed(d.text!)).toBe(true);
    expect(deltas.map((d) => d.text).join("")).toBe(text);
    expect(events.at(-1)?.type).toBe("done");
  });
});
