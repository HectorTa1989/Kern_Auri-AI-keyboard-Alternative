# S8: will App Review accept the keyboard, Full Access prompt and mic window?

**Status: notes drafted, nothing submitted.**

## What I could and could not read

I could not read the primary text of Apple's App Review Guidelines section 4.4.1 in this session. The wording
below comes from Apple Developer Forums posts that quote it, plus older third-party quotes. **Read 4.4.1 on
developer.apple.com yourself before submitting.**

As quoted there, 4.4.1 says keyboard extensions must: provide keyboard input functionality; provide a method for
progressing to the next keyboard; remain functional without full network access; provide number and decimal
keyboard types as described in the App Extension Programming Guide; and, as quoted in a 2026 forum thread, they
must not launch other apps besides Settings.

Apple's "Configuring open access for a custom keyboard" documentation says a keyboard without open access has no
network and cannot write to the shared container (reading is permitted).

## Consequences for Kern

- Typing must work with Full Access off. The Phase 0 keyboard does (only the mic key and the debug log need it).
  Reviewers test this.
- There must be a next-keyboard key. It is shown when `needsInputModeSwitchKey` is true.
- Number and decimal keyboard types are required by the guideline as quoted. **The Phase 0 keyboard does not
  provide them.** Do not submit a public build until Phase 1 adds them. A TestFlight external review is the first
  place this would show up.
- The keyboard never launches the app. The mic window is started from inside Kern.

## Draft notes for the reviewer (TestFlight external review)

> Kern is a keyboard that types without any permissions. "Allow Full Access" is optional and only enables
> dictation: a microphone key that asks the Kern app, which the person has opened and started, to record.
> The keyboard never accesses the microphone itself and never launches another app. With Full Access off the keyboard
> types normally and the microphone key explains how to enable dictation. This build records no audio and sends no
> text anywhere. It measures whether the keyboard and app can hand off a microphone session.

## Full Access explanation text (for onboarding, plain language)

> Typing works without Full Access. Turn it on only if you want to dictate. Full Access lets Kern ask its app to
> use the microphone for you, and lets Kern's AI features send the text you choose to our service. Kern never
> sends what you type unless you tap a tool.

(The second sentence describes later phases. Remove it until it is true.)

## Reviewer screen-recording script

1. Fresh install. Settings, General, Keyboard, Keyboards, add Kern. Do not enable Full Access.
2. Open Notes. Switch to Kern with the globe key. Type, delete. Switch back with the globe key.
3. Tap the mic key: the keyboard explains that Full Access is needed.
4. Enable Full Access. Open Kern, start a mic window, return to Notes, tap the mic key twice.

## Verdict: ______
