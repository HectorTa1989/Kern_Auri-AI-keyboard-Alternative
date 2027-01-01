import { describe, expect, it } from "vitest";
import { MODEL, WorkersAiProvider } from "../src/providers/workers-ai";

describe("WorkersAiProvider", () => {
  it("passes prompts and output limit and reports model usage", async () => {
    const calls: unknown[] = [];
    const provider = new WorkersAiProvider({
      async run(model, input) {
        calls.push({ model, input });
        return { choices: [{ message: { content: "Edited text" } }], usage: { prompt_tokens: 12, completion_tokens: 3 } };
      },
    });
    const events = [];
    for await (const event of provider.stream({ system: "rules", user: "text", maxOutputTokens: 50 })) events.push(event);
    expect(calls).toEqual([{ model: MODEL, input: {
      messages: [{ role: "system", content: "rules" }, { role: "user", content: "text" }],
      max_completion_tokens: 50,
    } }]);
    expect(events).toEqual([{ type: "delta", text: "Edited text" }, { type: "usage", in: 12, out: 3 }]);
  });

  it("fails closed on an unexpected response", async () => {
    const provider = new WorkersAiProvider({ run: async () => ({ response: "wrong shape" }) });
    await expect(async () => {
      for await (const _ of provider.stream({ system: "rules", user: "text", maxOutputTokens: 50 })) { /* consume */ }
    }).rejects.toThrow(/Invalid Workers AI response/);
  });
});
