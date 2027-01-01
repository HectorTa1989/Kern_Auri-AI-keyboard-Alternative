import type { WorkersAiBinding } from "../env";
import type { Provider, ProviderEvent, ProviderRequest } from "./types";

// This model is explicitly chosen for launch evaluation; quality and latency still need live measurements.
export const MODEL = "@cf/google/gemma-4-26b-a4b-it";

function record(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === "object" && !Array.isArray(value)
    ? value as Record<string, unknown> : null;
}

/** Converts a Workers AI chat completion to the gateway's provider events. */
export class WorkersAiProvider implements Provider {
  constructor(private readonly binding: WorkersAiBinding) {}

  async *stream(req: ProviderRequest): AsyncGenerator<ProviderEvent> {
    if (req.signal?.aborted) return;
    const raw = record(await this.binding.run(MODEL, {
      messages: [{ role: "system", content: req.system }, { role: "user", content: req.user }],
      max_completion_tokens: req.maxOutputTokens,
    }));
    if (req.signal?.aborted) return;
    const choice = Array.isArray(raw?.choices) ? record(raw.choices[0]) : null;
    const message = record(choice?.message);
    const content = message?.content;
    if (typeof content !== "string") throw new Error("Invalid Workers AI response");
    yield { type: "delta", text: content };
    const usage = record(raw?.usage);
    const input = usage?.prompt_tokens;
    const output = usage?.completion_tokens;
    if (typeof input === "number" && Number.isFinite(input) && input >= 0 &&
        typeof output === "number" && Number.isFinite(output) && output >= 0) {
      yield { type: "usage", in: input, out: output };
    }
  }
}
