import type { Provider, ProviderEvent, ProviderRequest } from "./types";

export interface MockOptions {
  respond?: (req: ProviderRequest) => string;
  chunkSize?: number;
  /** Throw after emitting this many deltas. */
  failAfter?: number;
  failWith?: Error;
}

/** Deterministic stand-in for a real provider. Used in tests and in development only. */
export class MockProvider implements Provider {
  calls: ProviderRequest[] = [];
  constructor(private opts: MockOptions = {}) {}

  async *stream(req: ProviderRequest): AsyncGenerator<ProviderEvent> {
    this.calls.push(req);
    const input = /<text>([\s\S]*?)<\/text>/.exec(req.user)?.[1] ?? "";
    const full = this.opts.respond ? this.opts.respond(req) : input.charAt(0).toUpperCase() + input.slice(1);
    const size = this.opts.chunkSize ?? 5;
    let n = 0;
    for (let i = 0; i < full.length; i += size) {
      if (req.signal?.aborted) return;
      if (this.opts.failAfter !== undefined && n >= this.opts.failAfter) throw this.opts.failWith ?? new Error("mock failure");
      yield { type: "delta", text: full.slice(i, i + size) };
      n++;
    }
    if (this.opts.failAfter !== undefined && n >= this.opts.failAfter) throw this.opts.failWith ?? new Error("mock failure");
    yield { type: "usage", in: Math.ceil((req.system.length + req.user.length) / 4), out: Math.ceil(full.length / 4) };
  }
}
