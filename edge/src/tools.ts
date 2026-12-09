// Tool-call validation. The JSON Schemas in spec/tools/ describe the structure; this file adds the checks a schema
// cannot express: real calendar dates, valid UTC offsets, and end after start. Both are cross-checked against
// spec/vectors/tools.json.
export const TOOL_NAMES = ["calendar.create", "reminder.create", "contact.lookup"] as const;
export type ToolName = (typeof TOOL_NAMES)[number];
export const isTool = (v: unknown): v is ToolName => typeof v === "string" && (TOOL_NAMES as readonly string[]).includes(v);

export const TOOL_DOCS: Record<ToolName, string> = {
  "calendar.create": "args {title, start, end?, allDay?, location?, notes?}. Add an event.",
  "reminder.create": "args {title, due?, notes?}. Add a reminder.",
  "contact.lookup": "args {query}. Look up a contact by name. Read-only.",
};

export type ToolResult = { ok: true; args: Record<string, unknown> } | { ok: false; reason: string };

const chars = (s: string) => [...s].length;
const fail = (reason: string): ToolResult => ({ ok: false, reason });

function daysInMonth(y: number, m: number): number {
  if (m === 2) return (y % 4 === 0 && y % 100 !== 0) || y % 400 === 0 ? 29 : 28;
  return [4, 6, 9, 11].includes(m) ? 30 : 31;
}

function parseDate(s: string): { y: number; m: number; d: number } | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (!m) return null;
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  if (mo < 1 || mo > 12 || d < 1 || d > daysInMonth(y, mo)) return null;
  return { y, m: mo, d };
}

/** Milliseconds since the epoch, or null when the string is not a real instant with an explicit UTC offset. */
export function parseDateTime(s: string): number | null {
  const m = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.(\d+))?)?(Z|([+-])(\d{2}):(\d{2}))$/.exec(s);
  if (!m) return null;
  const date = parseDate(m[1] as string);
  if (!date) return null;
  const [h, mi, sec] = [Number(m[2]), Number(m[3]), Number(m[4] ?? "0")];
  if (h > 23 || mi > 59 || sec > 59) return null;
  let offsetMin = 0;
  if (m[6] !== "Z") {
    const total = Number(m[8]) * 60 + Number(m[9]);
    if (Number(m[9]) > 59) return null;
    if (m[7] === "+" && total > 14 * 60) return null;
    if (m[7] === "-" && total > 12 * 60) return null;
    offsetMin = (m[7] === "+" ? 1 : -1) * total;
  }
  const frac = m[5] ? Number(`0.${m[5]}`) * 1000 : 0;
  return Date.UTC(date.y, date.m - 1, date.d, h, mi, sec, Math.floor(frac)) - offsetMin * 60_000;
}

const dateOnlyMs = (s: string): number | null => {
  const d = parseDate(s);
  return d ? Date.UTC(d.y, d.m - 1, d.d) : null;
};

function shape(args: unknown, allowed: string[], required: string[]): Record<string, unknown> | string {
  if (typeof args !== "object" || args === null || Array.isArray(args)) return "args must be an object";
  const o = args as Record<string, unknown>;
  for (const k of Object.keys(o)) if (!allowed.includes(k)) return `unknown field ${k}`;
  for (const k of required) if (!(k in o)) return `missing ${k}`;
  return o;
}

function text(o: Record<string, unknown>, key: string, max: number, optional = false): string | null {
  const v = o[key];
  if (v === undefined && optional) return null;
  if (typeof v !== "string" || chars(v) < 1 || chars(v) > max) return `${key} must be a string of 1 to ${max} characters`;
  return null;
}

export function validateToolCall(tool: unknown, args: unknown): ToolResult {
  if (!isTool(tool)) return fail("unknown tool");
  if (tool === "contact.lookup") {
    const o = shape(args, ["query"], ["query"]);
    if (typeof o === "string") return fail(o);
    const e = text(o, "query", 100);
    return e ? fail(e) : { ok: true, args: { query: o.query } };
  }
  if (tool === "reminder.create") {
    const o = shape(args, ["title", "due", "notes"], ["title"]);
    if (typeof o === "string") return fail(o);
    const e = text(o, "title", 200) ?? text(o, "notes", 1000, true);
    if (e) return fail(e);
    if (o.due !== undefined && (typeof o.due !== "string" || parseDateTime(o.due) === null)) return fail("due must be a real date and time with a UTC offset");
    return { ok: true, args: { ...o } };
  }
  const o = shape(args, ["title", "start", "end", "allDay", "location", "notes"], ["title", "start"]);
  if (typeof o === "string") return fail(o);
  const e = text(o, "title", 200) ?? text(o, "location", 200, true) ?? text(o, "notes", 1000, true);
  if (e) return fail(e);
  if (o.allDay !== undefined && typeof o.allDay !== "boolean") return fail("allDay must be a boolean");
  if (typeof o.start !== "string" || (o.end !== undefined && typeof o.end !== "string")) return fail("start and end must be strings");
  if (o.allDay === true) {
    const s = dateOnlyMs(o.start);
    const en = o.end === undefined ? s : dateOnlyMs(o.end as string);
    if (s === null || en === null) return fail("all-day events need real dates like 2026-12-25");
    if ((en as number) < s) return fail("end must not be before start");
  } else {
    const s = parseDateTime(o.start);
    if (s === null) return fail("start must be a real date and time with a UTC offset");
    if (o.end !== undefined) {
      const en = parseDateTime(o.end as string);
      if (en === null) return fail("end must be a real date and time with a UTC offset");
      if (en <= s) return fail("end must be after start");
    }
  }
  return { ok: true, args: { ...o } };
}
