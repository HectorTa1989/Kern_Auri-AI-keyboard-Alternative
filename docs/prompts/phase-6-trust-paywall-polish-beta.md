# Phase 6: trust, paywall, polish and beta (weeks 20 to 22)

**Depends on:** Phases 1 to 5. **Read first:** `CLAUDE.md`, plan sections 3.8, 3.9, 4.7, 8, 9, 10.

## Mission

Make it safe, honest and installable by strangers: subscriptions, onboarding, privacy disclosures built from the real data flows, an accessibility pass, crash reporting, store assets and public beta builds. Finish with an audit of every claim the product makes against the evidence.

## Ground rules for this phase

- Ask me before choosing RevenueCat or Qonversion, and before choosing a crash reporter. Verify each one's current pricing, privacy behaviour and what it collects, and log it.
- The paywall must follow the design rules: no dark patterns, no fake countdowns, no hidden close button, the price and renewal terms plainly stated, restore purchases easy to find.
- Privacy disclosures are generated from a code audit of actual data flows, not from templates.
- Nothing is submitted to a store by you. You prepare; I submit.

## Tasks, in order

### 6.1 Subscriptions

1. Integrate the chosen SDK on both platforms. Entitlements: `free` and `pro`. Verify current setup steps in official docs; list the console steps I must do by hand.
2. Gateway: `GET /v1/entitlement` backed by the provider's webhooks, with signature verification. Test with recorded webhook fixtures. Quotas read the entitlement; a failed lookup falls back to free limits, never to unlimited.
3. Products: monthly and annual (I'll confirm price points). Don't add a weekly plan unless I ask.
4. Free tier quotas as settings in the gateway, not constants in the apps, so I can tune them without a release.

### 6.2 Paywall and quota UX

1. A paywall in the design language: the voice face for the headline, the page face for terms, tokens for everything. Show exactly what Pro unlocks (unlimited use, all themes and layouts, longer text).
2. Quota states in the keyboard: remaining free allowance, a plain message when exhausted ("You've used today's free dictation. It resets at midnight."), and a single tap to the paywall. Typing is never gated.
3. Restore purchases, manage subscription links, and an honest cancellation note.

### 6.3 Onboarding

1. Enabling the keyboard (steps per platform), what Full Access does and doesn't do on iOS in plain language, the microphone window explained with the system indicator, notification and calendar permissions only when needed.
2. A try-it field with the keyboard live, showing the tone strip morph once as the single orchestrated first-run moment.
3. Skippable at every step. No account creation anywhere.

### 6.4 Privacy and disclosures

1. Audit: list every network call, every stored field, every permission, every SDK, with what leaves the device. Output `docs/privacy-audit.md`.
2. From the audit, draft: the Apple privacy manifest (`PrivacyInfo.xcprivacy`) and App Privacy answers, the Google Play Data safety answers, and the privacy policy text. Verify against the current forms. I'm the one who files them; flag anything you're unsure of.
3. A test that fails if a new network endpoint appears without an audit entry.

### 6.5 Accessibility pass

TalkBack and VoiceOver labels for every key, tool, slip and redline mark; contrast checks against tokens (script them); large-text behaviour in the app; reduced motion for every motion moment in plan 3.6. Produce a checklist with results columns for me to fill in.

### 6.6 Crash reporting and quality gates

1. Integrate the chosen reporter with the minimum data, no user text, no keystrokes, no breadcrumbs containing text. Verify what it collects by default and switch off the rest.
2. A regression pass on the Redmi 10: latency budgets from plan section 8.1, with a results template for me. On iOS, memory readouts from the debug overlay.

### 6.7 Store and beta assets

1. Store listing copy for both stores (plain language, no claims you can't back), keyword suggestions with reasoning, and a screenshot plan: tone strip mid-morph, a redline, the ledger, the Library proof sheet. No purple gradients, no phone-in-hand stock mockups.
2. TestFlight public group setup notes, Play testing track setup notes, and a release checklist. Verify Google's current testing requirements for new developer accounts and tell me the earliest honest launch date that follows from them.
3. Landing page: a short Next.js page with the tone morph demo as the hero. Same tokens, same rules.

### 6.8 Claims audit

Create `docs/claims-audit.md`: a table of every claim in the store listing, onboarding, paywall and landing page against the evidence (a test, a measurement, a doc). Anything without evidence is removed or reworded. This includes anything about speed, accuracy, privacy and "on-device".

## Done means

- A stranger can install the beta, enable the keyboard, dictate, fix text, accept a redline, approve an action, subscribe and cancel, with no account.
- `privacy-audit.md` and `claims-audit.md` are complete and have no unresolved rows.
- Accessibility and performance checklists are ready, with all device results either filled by me or marked awaiting.
- `docs/phase-6-verdict.md`: remaining risks and the first three things to do after beta feedback.

## Hand back to me

Store submissions, price decisions, filling the checklists, and the go or no-go.

## Report back

Use the format in `CLAUDE.md`.
