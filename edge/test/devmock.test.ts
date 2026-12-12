import { describe, expect, it } from "vitest";
import { devAnswer } from "../src/providers/devmock";
import { renderPrompt } from "../src/prompts";

const answer = (task: "fix" | "rephrase" | "translate" | "continue", text: string, extra: { style?: any; targetLang?: any } = {}) => {
  const r = renderPrompt({ task, text, ...extra });
  return devAnswer({ system: r.system, user: r.user, maxOutputTokens: r.maxOutputTokens });
};

describe("dev provider reads the real prompts", () => {
  it("fixes typos and capitalises", () => { expect(answer("fix", "hey sara, i wanted to follow up on the the proposal")).toBe("Hey sara, I wanted to follow up on the proposal"); });
  it("rephrase styles change the text", () => {
    expect(answer("rephrase", "it is really very good", { style: "shorter" })).toBe("It is good");
    expect(answer("rephrase", "I can't come, I don't know", { style: "formal" })).toContain("cannot");
  });
  it("translate names the language from the prompt", () => { expect(answer("translate", "hello", { targetLang: "vi" })).toBe("[Vietnamese] hello"); expect(answer("translate", "hi", { targetLang: "zh-Hans" })).toBe("[Chinese (Simplified)] hi"); });
  it("continue gives a continuation", () => { expect(answer("continue", "Thanks.")).toContain("Let me know"); });
});
