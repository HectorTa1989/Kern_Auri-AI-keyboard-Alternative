# Kern: project rules for Claude Code

Put this file at the repo root as `CLAUDE.md`. Put `kern-building-plan.md` at `docs/kern-building-plan.md`. Every phase prompt assumes both exist and tells you to read the plan sections it needs.

## What this project is

Kern is a keyboard with an assistant inside it, built natively: Kotlin on Android, Swift on iOS. A companion app holds chat, recordings, transcripts and notes. It is an alternative to Auri: AI Keyboard & Assistant. Do not copy Auri's name, icon, copy, screenshots or UI.

The plan is the source of truth for scope, architecture and design. If a prompt and the plan disagree, stop and ask which one wins. Do not guess.

## Repo layout (from plan section 4.1)

```
spec/        tokens, prompts, api (openapi.yaml), tools, vectors, evals, layouts
android/     app, ime, core, feature-*
ios/         project.yml (XcodeGen), Packages/KernCore, Packages/KernUI, Kern, KernKeyboard
edge/        Cloudflare Worker (Hono, TypeScript)
docs/        plan, spikes, verification-log.md
.github/     workflows
```

## Hard rules

1. **Spec first.** Anything pure (diff engine, Telex/VNI, tone mapping, answer-block parsing, token generation, layout parsing) is defined once as JSON test vectors in `spec/vectors/`. Implement it in Kotlin and in Swift. CI fails if either implementation fails a vector.
2. **Manual DI, MVVM.** A composition root (`AppContainer` on Android, an equivalent on iOS). No Hilt, no Dagger, no service locators hidden in singletons.
3. **No bluffing.** Before using any API, library, licence, OS behaviour or provider feature, check the current official documentation. Record what you checked in `docs/verification-log.md` (what, source URL, date, verdict). Never invent an API name. If you are unsure, say so, write a spike, and carry on with something else. READMEs state limitations honestly.
4. **You cannot run my devices.** You can't install on my Redmi 10 or iPhone 13 Pro. Never write "tested on device" or invent a measurement. Write the code and the instrumentation, then give me an exact checklist with a results table to fill in, and mark the item "awaiting device result" until I paste numbers.
5. **Environment.** I develop on Windows with no Mac and no dedicated GPU. Give me Windows (PowerShell) commands for Android work. iOS is built and signed only in GitHub Actions using XcodeGen and fastlane; never tell me to open Xcode. Android work targets my physical phone over Wi-Fi adb, not the emulator.
6. **Free and on-device first.** Don't add a paid service, SDK or provider without flagging the cost and asking. Never hardcode a key. Secrets live in environment variables, Wrangler secrets or GitHub secrets.
7. **Privacy is the product.** No keystroke logging. No AI, learning, clipboard suggestions or dictation upload in secure fields. The gateway never logs request or response bodies, only counters. Every network call that carries user text writes a local ledger entry.
8. **Design rules** (plan section 3). Colours, type and shapes come only from `spec/tokens/tokens.json` through the generated files, never hardcoded. Cyan, magenta and yellow keep their meanings. Cyan is never body text. No cards, no chat bubbles, no sparkle icons, no gradients. Sentence case; no ALL-CAPS labels. Motion only in the moments the plan lists, each with a reduced-motion fallback. Colour never carries meaning alone.
9. **Licences.** No GPL code or GPL-derived dictionaries in this closed-source app. Check the licence of every dependency, font and word list and log it.
10. **Surgical changes.** Don't rewrite working code to tidy it. Small commits, one concern each. Run the relevant tests before saying something works, and show the command and its output.
11. **Ask before irreversible choices:** product name, provider selection, pricing, anything that costs money, anything that touches my Apple Developer or Google Play accounts.

## Android UI rule

The keyboard and the companion app use only the Android framework (plain Views, no Compose, no AndroidX). That is deliberate: it can be compile-checked against `android.jar` without Maven. Do not add Compose or AndroidX without saying what verification is lost. The phase prompts in `docs/prompts/` that mention Compose are out of date on this point; `docs/STATUS.md` is current.

## Performance and memory floors

- The Redmi 10 is the Android performance floor. Budgets are in plan section 8.1.
- The iOS keyboard extension has a small, unpublished memory cap. Reports say roughly 30 to 48 MB. Stay conservative: no large fonts, no on-device models, no heavy SwiftUI trees on the key path.

## How to report at the end of every task

1. What you changed (files and one line each).
2. What you verified, with the command and output.
3. What you could not verify and why (device needed, account needed, doc unclear).
4. Open questions for me, most blocking first.
5. The next task you would do.

Keep it short. No victory laps.
