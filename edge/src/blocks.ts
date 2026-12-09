// Normalises what a model returns into the typed blocks the apps render. Anything that does not fit is dropped or
// reduced to a paragraph; nothing unvalidated reaches a client. Verified against spec/vectors/blocks.json and
// cross-checked against spec/blocks/schema.json.
import { isTool, validateToolCall, type ToolName } from "./tools";

export type Block =
  | { type: "paragraph"; text: string }
  | { type: "steps"; items: string[] }
  | { type: "compare"; columns: string[]; rows: string[][] }
  | { type: "table"; columns: string[]; rows: string[][] }
  | { type: "chart"; kind: "bar" | "line"; title?: string; unit?: string; xLabels: string[]; series: { name: string; values: number[] }[] }
  | { type: "place"; name: string; address?: string; note?: string }
  | { type: "proposal"; id: string; tool: ToolName; args: Record<string, unknown>; summary: string; needsApproval: true };

export const LIMITS = { maxBlocks: 20, maxProposals: 3, maxRawChars: 65_536, paragraph: 8000 } as const;

const chars = (s: string) => [...s].length;
const isObj = (v: unknown): v is Record<string, unknown> => typeof v === "object" && v !== null && !Array.isArray(v);
const str = (v: unknown, min: number, max: number): v is string => typeof v === "string" && chars(v) >= min && chars(v) <= max;
const strArr = (v: unknown, minN: number, maxN: number, minC: number, maxC: number): v is string[] =>
  Array.isArray(v) && v.length >= minN && v.length <= maxN && v.every((x) => str(x, minC, maxC));

function grid(columns: unknown, rows: unknown, cols: [number, number], maxRows: number): { columns: string[]; rows: string[][] } | null {
  if (!strArr(columns, cols[0], cols[1], 0, 60)) return null;
  if (!Array.isArray(rows) || rows.length < 1 || rows.length > maxRows) return null;
  if (!rows.every((r) => strArr(r, columns.length, columns.length, 0, 200))) return null;
  return { columns, rows: rows as string[][] };
}

/** Returns the clean block, or null if it is invalid. Proposals come back without an id; the caller assigns one. */
function normalize(b: unknown): Omit<Block, "id"> | Block | null {
  if (!isObj(b)) return null;
  switch (b.type) {
    case "paragraph":
      return str(b.text, 1, LIMITS.paragraph) ? { type: "paragraph", text: b.text } : null;
    case "steps":
      return strArr(b.items, 1, 30, 1, 500) ? { type: "steps", items: b.items } : null;
    case "compare": {
      const g = grid(b.columns, b.rows, [2, 5], 12);
      return g ? { type: "compare", ...g } : null;
    }
    case "table": {
      const g = grid(b.columns, b.rows, [1, 8], 30);
      return g ? { type: "table", ...g } : null;
    }
    case "chart": {
      if ((b.kind !== "bar" && b.kind !== "line") || !strArr(b.xLabels, 2, 50, 1, 40)) return null;
      if (!Array.isArray(b.series) || b.series.length < 1 || b.series.length > 6) return null;
      const n = b.xLabels.length;
      const series: { name: string; values: number[] }[] = [];
      for (const s of b.series) {
        if (!isObj(s) || !str(s.name, 1, 60) || !Array.isArray(s.values) || s.values.length !== n) return null;
        if (!s.values.every((v) => typeof v === "number" && Number.isFinite(v))) return null;
        series.push({ name: s.name, values: s.values as number[] });
      }
      if (b.title !== undefined && !str(b.title, 1, 120)) return null;
      if (b.unit !== undefined && !str(b.unit, 1, 20)) return null;
      return { type: "chart", kind: b.kind, ...(b.title !== undefined ? { title: b.title as string } : {}), ...(b.unit !== undefined ? { unit: b.unit as string } : {}), xLabels: b.xLabels, series };
    }
    case "place": {
      if (!str(b.name, 1, 120)) return null;
      if (b.address !== undefined && !str(b.address, 1, 200)) return null;
      if (b.note !== undefined && !str(b.note, 1, 300)) return null;
      return { type: "place", name: b.name, ...(b.address !== undefined ? { address: b.address as string } : {}), ...(b.note !== undefined ? { note: b.note as string } : {}) };
    }
    case "proposal": {
      if (!isTool(b.tool) || !str(b.summary, 1, 200)) return null;
      const r = validateToolCall(b.tool, b.args);
      // The model's own id and needsApproval fields are ignored on purpose.
      return r.ok ? ({ type: "proposal", tool: b.tool, args: r.args, summary: b.summary } as Omit<Block, "id">) : null;
    }
    default:
      return null;
  }
}

export type ParseResult = { ok: true; blocks: Block[]; invalid: number } | { ok: false };

export function parseModelOutput(raw: string, opts: { allowProposals?: boolean } = {}): ParseResult {
  const allowProposals = opts.allowProposals ?? true;
  if (raw.length > LIMITS.maxRawChars) return { ok: false };
  let text = raw.trim();
  const fence = /^```[A-Za-z]*\s*\n?([\s\S]*?)\n?```$/.exec(text);
  if (fence) text = (fence[1] as string).trim();
  let value: unknown;
  try { value = JSON.parse(text); } catch { return { ok: false }; }
  const list = Array.isArray(value) ? value : isObj(value) && Array.isArray(value.blocks) ? value.blocks : null;
  if (!list || list.length === 0) return { ok: false };

  const blocks: Block[] = [];
  let invalid = Math.max(0, list.length - LIMITS.maxBlocks);
  let proposals = 0;
  for (const el of list.slice(0, LIMITS.maxBlocks)) {
    const n = normalize(el);
    if (n && n.type === "proposal") {
      if (!allowProposals || proposals >= LIMITS.maxProposals) { invalid++; continue; }
      proposals++;
      blocks.push({ ...(n as Omit<Extract<Block, { type: "proposal" }>, "id">), id: `p${proposals}`, needsApproval: true });
      continue;
    }
    if (n) { blocks.push(n as Block); continue; }
    invalid++;
    // A block we cannot use but that carries plain text becomes a paragraph. Invalid proposals never do.
    if (isObj(el) && el.type !== "proposal" && typeof el.text === "string" && el.text.length > 0) {
      blocks.push({ type: "paragraph", text: [...el.text].slice(0, LIMITS.paragraph).join("") });
    }
  }
  return blocks.length === 0 ? { ok: false } : { ok: true, blocks, invalid };
}

/** Used when the model never produced valid JSON twice: show its words rather than nothing. */
export function fallbackBlocks(raw: string): Block[] | null {
  let text = raw.trim();
  const fence = /^```[A-Za-z]*\s*\n?([\s\S]*?)\n?```$/.exec(text);
  if (fence) text = (fence[1] as string).trim();
  if (!text) return null;
  return [{ type: "paragraph", text: [...text].slice(0, LIMITS.paragraph).join("") }];
}
