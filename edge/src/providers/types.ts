export interface ProviderRequest { system: string; user: string; maxOutputTokens: number; signal?: AbortSignal }
export type ProviderEvent = { type: "delta"; text: string } | { type: "usage"; in: number; out: number };
export interface Provider { stream(req: ProviderRequest): AsyncIterable<ProviderEvent> }
