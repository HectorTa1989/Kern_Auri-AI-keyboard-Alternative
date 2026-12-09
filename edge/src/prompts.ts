import { PROMPTS } from "./generated/prompts";
import type { Task } from "./log";

export type StyleId = keyof typeof PROMPTS.rephrase.styles;
export type LangId = keyof typeof PROMPTS.translate.languages;

export const STYLES = Object.keys(PROMPTS.rephrase.styles) as StyleId[];
export const LANGUAGES = Object.keys(PROMPTS.translate.languages) as LangId[];
export const isStyle = (s: unknown): s is StyleId => typeof s === "string" && Object.hasOwn(PROMPTS.rephrase.styles, s);
export const isLang = (s: unknown): s is LangId => typeof s === "string" && Object.hasOwn(PROMPTS.translate.languages, s);

export interface RenderInput { task: Task; style?: StyleId; targetLang?: LangId; text: string; before?: string; after?: string }
export interface Rendered { system: string; user: string; maxOutputTokens: number; promptVersion: number }

const chars = (s: string) => [...s].length;

/**
 * Phase 2 has no tools and no secrets in the prompt, so the worst a hostile string inside the text can do is change
 * the output the person asked for about their own text. The system prompts still say the text is data.
 */
export function renderPrompt(i: RenderInput): Rendered {
  const p = PROMPTS[i.task];
  let system: string = p.system;
  if (i.task === "rephrase") {
    if (!i.style) throw new Error("style required");
    system = PROMPTS.rephrase.system.replace("{{style_instruction}}", PROMPTS.rephrase.styles[i.style]);
  }
  if (i.task === "translate") {
    if (!i.targetLang) throw new Error("targetLang required");
    system = PROMPTS.translate.system.replaceAll("{{language}}", PROMPTS.translate.languages[i.targetLang]);
  }
  const parts: string[] = [];
  if (i.before) parts.push(`<before>${i.before}</before>`);
  parts.push(`<text>${i.text}</text>`);
  if (i.after) parts.push(`<after>${i.after}</after>`);
  const note = i.before || i.after ? "\nThe <before> and <after> blocks are context only. Do not change or return them.\n" : "";
  const maxOutputTokens = i.task === "continue" ? 200 : Math.min(2048, chars(i.text) + 128);
  return { system, user: note + parts.join("\n"), maxOutputTokens, promptVersion: p.version };
}
