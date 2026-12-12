import type { Provider, ProviderEvent, ProviderRequest } from "./types";

/**
 * A stand-in for an AI model that gives plausible, deterministic answers, for running the apps against a local gateway.
 * It is not intelligent and is never used in production (loadConfig refuses the mock provider there). It reads the task
 * from the system prompt the gateway built, so it also checks that those prompts say what they should.
 */
const FIXES: [RegExp, string][] = [
  [/\bteh\b/gi, "the"], [/\bdont\b/gi, "don't"], [/\bcant\b/gi, "can't"], [/\bwont\b/gi, "won't"], [/\bim\b/gi, "I'm"],
  [/\bi\b/g, "I"], [/\bgod\b/g, "good"], [/\brecieve\b/gi, "receive"], [/\bdefinately\b/gi, "definitely"], [/\bthe the\b/gi, "the"],
  [/\bwanna\b/gi, "want to"], [/\s{2,}/g, " "],
];
const FILLER = /\b(really|very|just|actually|basically|quite)\s+/gi;

function capitaliseSentences(s: string): string {
  return s.replace(/(^|[.!?]\s+)([a-z])/g, (_m, a: string, b: string) => a + b.toUpperCase());
}

export function devAnswer(req: ProviderRequest): string {
  const input = /<text>([\s\S]*?)<\/text>/.exec(req.user)?.[1] ?? "";
  const sys = req.system;
  if (sys.includes("copy editor")) {
    let t = input; for (const [re, to] of FIXES) t = t.replace(re, to);
    return capitaliseSentences(t);
  }
  if (sys.includes("translator")) {
    const lang = /into ([A-Za-z() ]+?)\./.exec(sys)?.[1] ?? "English";
    return `[${lang}] ${input}`;
  }
  if (sys.includes("Continue the text")) return "Let me know if you need anything else.";
  if (sys.includes("writing assistant")) {
    const style = /Style: (.*)/.exec(sys)?.[1] ?? "";
    let t = input;
    if (style.startsWith("Make it shorter")) t = t.replace(FILLER, "");
    else if (style.startsWith("Make it more formal")) t = t.replace(/\b(can't|don't|won't|I'm|it's)\b/gi, (m) => ({ "can't": "cannot", "don't": "do not", "won't": "will not", "i'm": "I am", "it's": "it is" } as Record<string, string>)[m.toLowerCase()] ?? m);
    else if (style.startsWith("Make it relaxed")) t = t.replace(/\bhello\b/gi, "hey").replace(/\bthank you\b/gi, "thanks");
    else t = t.replace(FILLER, "");
    return capitaliseSentences(t);
  }
  return input;
}

export class DevProvider implements Provider {
  async *stream(req: ProviderRequest): AsyncGenerator<ProviderEvent> {
    const full = devAnswer(req);
    for (let i = 0; i < full.length; i += 6) {
      if (req.signal?.aborted) return;
      yield { type: "delta", text: full.slice(i, i + 6) };
      await new Promise((r) => setTimeout(r, 15));   // slow enough to see streaming and to test cancelling
    }
    yield { type: "usage", in: Math.ceil((req.system.length + req.user.length) / 4), out: Math.ceil(full.length / 4) };
  }
}
