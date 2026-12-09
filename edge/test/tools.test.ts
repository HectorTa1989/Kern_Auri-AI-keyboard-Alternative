import { describe, expect, it } from "vitest";
import vectors from "../../spec/vectors/tools.json";
import { parseDateTime, validateToolCall } from "../src/tools";

describe("tool vectors", () => {
  it("has plenty of cases", () => { expect(vectors.cases.length).toBeGreaterThanOrEqual(40); });
  for (const c of vectors.cases) {
    it(c.name, () => {
      const r = validateToolCall(c.tool, c.args);
      expect(r.ok, r.ok ? "" : r.reason).toBe(c.valid);
    });
  }
});

describe("parseDateTime", () => {
  it("applies the offset", () => {
    expect(parseDateTime("2026-12-11T09:00:00+07:00")).toBe(Date.UTC(2026, 11, 11, 2, 0, 0));
    expect(parseDateTime("2026-12-11T09:00:00-05:30")).toBe(Date.UTC(2026, 11, 11, 14, 30, 0));
    expect(parseDateTime("2026-12-11T09:00Z")).toBe(Date.UTC(2026, 11, 11, 9, 0, 0));
  });
  it("handles day and year rollover through the offset", () => {
    expect(parseDateTime("2027-01-01T00:30:00+01:00")).toBe(Date.UTC(2026, 11, 31, 23, 30, 0));
  });
  it("keeps fractional seconds", () => {
    expect(parseDateTime("2026-12-11T09:00:00.250Z")).toBe(Date.UTC(2026, 11, 11, 9, 0, 0, 250));
  });
  it("rejects lookalikes", () => {
    for (const s of ["2026-12-11 09:00:00Z", "2026-12-11T09:00:00", "2026-12-11T9:00:00Z", "2100-02-29T00:00:00Z", "2026-13-01T00:00:00Z", "2026-00-10T00:00:00Z", "2026-12-00T00:00:00Z", ""])
      expect(parseDateTime(s), s).toBeNull();
    expect(parseDateTime("2000-02-29T00:00:00Z")).not.toBeNull();
  });
  it("accepts the real extreme offsets only", () => {
    expect(parseDateTime("2026-12-11T09:00:00+14:00")).not.toBeNull();
    expect(parseDateTime("2026-12-11T09:00:00+14:01")).toBeNull();
    expect(parseDateTime("2026-12-11T09:00:00-12:00")).not.toBeNull();
    expect(parseDateTime("2026-12-11T09:00:00-12:01")).toBeNull();
    expect(parseDateTime("2026-12-11T09:00:00+05:45")).not.toBeNull();
  });
});

describe("validateToolCall robustness", () => {
  it("rejects non-object args and unknown tools", () => {
    for (const a of [null, undefined, "x", 5, [], [1]]) expect(validateToolCall("reminder.create", a).ok).toBe(false);
    expect(validateToolCall("calendar.delete", {}).ok).toBe(false);
    expect(validateToolCall(undefined, {}).ok).toBe(false);
  });
  it("does not accept prototype tricks", () => {
    expect(validateToolCall("reminder.create", JSON.parse('{"title":"a","__proto__":{"x":1}}')).ok).toBe(false);
    expect(validateToolCall("constructor", {}).ok).toBe(false);
  });
  it("counts characters, not UTF-16 units", () => {
    expect(validateToolCall("reminder.create", { title: "\u{1F600}".repeat(200) }).ok).toBe(true);
    expect(validateToolCall("reminder.create", { title: "\u{1F600}".repeat(201) }).ok).toBe(false);
  });
});
