# Gateway setup: what only you can do

Written 2026-12-09. Nothing here has been run. The two attestation sections are written from memory of Google's and
Apple's documents and **must be checked against the current official pages before you build on them**.

## 1. Cloudflare

1. Create a Cloudflare account and install Wrangler (`npm i -D wrangler` inside `edge/`, or use your global install).
2. Set the secret: `wrangler secret put JWT_SECRET` with at least 32 random characters.
3. `wrangler dev` to try it locally. This has never been run; expect small fixes.
4. Do **not** deploy to production yet. `loadConfig` will refuse to start until a real provider adapter exists.

## 2. Choose a provider (decision needed)

Pick the AI provider and the models for each task (a small fast one for fix and translate, a mid one for rephrase and
continue). I did not price any provider. Check current pricing pages and tell me your choice. Then the adapter is one
file implementing `Provider` in `src/providers/`, plus a secret `PROVIDER_API_KEY`.

## 3. Android: Play Integrity

What you will need, in outline (verify): a Google Cloud project with the Play Integrity API enabled; that project linked
to your app in Play Console (App integrity); a service account the gateway uses to decode tokens; and a decision between
Google's "standard" and "classic" request types. The app requests a token bound to a request hash. The gateway decodes it
server-side and checks device integrity and that the package name and signing certificate match. The verifier belongs in
`src/attest.ts` as a second `AttestationVerifier`. It needs a real token from a real device to test.

## 4. iOS: App Attest

In outline (verify): enable the App Attest capability; the app calls `DCAppAttestService` to generate a key and an
attestation; the gateway checks the certificate chain to Apple's App Attest root, the nonce, the app ID (team ID plus
bundle ID) and the counter, and distinguishes development from production environments. Later requests use assertions.
This is the most intricate part of the gateway. Budget real time for it, and test with a real device build from the
TestFlight pipeline in `docs/ios-one-time-setup.md`.

## 5. Until those exist

The dev bypass (`ALLOW_DEV_BYPASS=true`, `ENVIRONMENT=development`) lets the apps talk to a local gateway for
development. It is refused in production by `loadConfig`, and a test proves it.
