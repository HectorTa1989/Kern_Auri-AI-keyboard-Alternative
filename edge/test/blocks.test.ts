import { describe, expect, it } from "vitest";
import vectors from "../../spec/vectors/blocks.json";
import { LIMITS, fallbackBlocks, parseModelOutput } from "../src/blocks";

describe("block vectors", () => {
  it("has plenty of cases", () => { expect(vectors.cases.length).toBeGreaterThanOrEqual(30); });
  for (const c of vectors.cases) {
    it(c.name, () => {
      const r = parseModelOutput(c.raw);
      expect(r.ok).toBe(c.ok);
      if (r.ok) { expect(r.blocks).toEqual(c.blocks); expect(r.invalid).toBe(c.invalid); }
    });
  }
});

describe("proposal handling", () => {
  const p = (i: number) => ({ type: "proposal", tool: "reminder.create", args: { title: `T${i}` }, summary: `S${i}` });
  it("keeps at most three proposals and counts the rest as invalid", () => {
    const r = parseModelOutput(JSON.stringify({ blocks: [1, 2, 3, 4, 5].map(p) }));
    expect(r.ok && r.blocks.map((b) => (b.type === "proposal" ? b.id : "?"))).toEqual(["p1", "p2", "p3"]);
    expect(r.ok && r.invalid).toBe(2);
  });
  it("drops every proposal when tools are not allowed", () => {
    const r = parseModelOutput(JSON.stringify({ blocks: [{ type: "paragraph", text: "hi" }, p(1)] }), { allowProposals: false });
    expect(r.ok && r.blocks).toEqual([{ type: "paragraph", text: "hi" }]);
    expect(r.ok && r.invalid).toBe(1);
  });
  it("every proposal needs approval, whatever the model said", () => {
    const r = parseModelOutput(JSON.stringify({ blocks: [{ ...p(1), needsApproval: false }] }));
    expect(r.ok && r.blocks.every((b) => b.type !== "proposal" || b.needsApproval === true)).toBe(true);
  });
});

describe("hostile input", () => {
  it("does not choke on prototype keys, deep nesting or huge arrays", () => {
    expect(parseModelOutput('{"__proto__":{"blocks":[]},"blocks":[{"type":"paragraph","text":"ok"}]}').ok).toBe(true);
    expect(parseModelOutput("[".repeat(5000)).ok).toBe(false);
    // Over the 64 KB raw limit: refused outright. Under it: only the first 20 blocks are used.
    expect(parseModelOutput(JSON.stringify({ blocks: Array.from({ length: 5000 }, () => ({ type: "paragraph", text: "x" })) })).ok).toBe(false);
    const many = parseModelOutput(JSON.stringify({ blocks: Array.from({ length: 1000 }, () => ({ type: "paragraph", text: "x" })) }));
    expect(many.ok && many.blocks.length).toBe(20);
    expect(many.ok && many.invalid).toBe(980);
    expect(LIMITS.maxBlocks).toBe(20);
  });
});

describe("fallbackBlocks", () => {
  it("wraps plain words as one paragraph and strips a fence", () => {
    expect(fallbackBlocks("  Hello there  ")).toEqual([{ type: "paragraph", text: "Hello there" }]);
    expect(fallbackBlocks("```\nhi\n```")).toEqual([{ type: "paragraph", text: "hi" }]);
    expect(fallbackBlocks("   ")).toBeNull();
  });
  it("truncates by characters", () => {
    const b = fallbackBlocks("\u{1F600}".repeat(9000));
    expect(b && b[0] && b[0].type === "paragraph" && [...b[0].text].length).toBe(8000);
  });
});
