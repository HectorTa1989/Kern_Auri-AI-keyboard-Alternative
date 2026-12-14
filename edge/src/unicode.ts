/**
 * Streams must never split a character across two events. JavaScript strings are UTF-16, so a model that streams in small
 * pieces can end a piece on the first half of an emoji. Some clients (Swift) cannot even represent half a character, and
 * would silently drop the event. This holds a trailing first half back and sends it with the next piece.
 */
export class SurrogateSafe {
  private carry = "";

  /** Takes the next piece of text; returns what is safe to send now (possibly empty). */
  push(text: string): string {
    const s = this.carry + text;
    this.carry = "";
    if (s.length > 0) {
      const last = s.charCodeAt(s.length - 1);
      if (last >= 0xd800 && last <= 0xdbff) { this.carry = s.slice(-1); return s.slice(0, -1); }
    }
    return s;
  }

  /** At the end of the stream, anything still held is a half character that never got its other half. */
  flush(): string {
    const c = this.carry;
    this.carry = "";
    return c ? "\ufffd" : "";
  }
}
