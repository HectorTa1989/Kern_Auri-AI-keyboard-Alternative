# iOS one-time setup

Everything here needs your Apple account, so it cannot be automated. Do these once, in order. None of it has
been tested end to end: the first CI run of the `beta` job is spike S6, and any step below may need adjusting.

## 1. Apple Developer Program

You need a paid Apple Developer Program membership to use TestFlight and an App Group. Note your **Team ID**
(Membership details page).

## 2. Pick the bundle prefix

Choose a reverse-DNS prefix you own, for example `com.yourname.kern`. It is permanent once you ship.
The app becomes `<prefix>` and the keyboard becomes `<prefix>.keyboard`. The App Group becomes `group.<prefix>`.

## 3. Register identifiers (developer.apple.com, Certificates, Identifiers & Profiles)

1. **App Groups:** create `group.<prefix>`.
2. **Identifiers, App IDs:** create `<prefix>` and `<prefix>.keyboard`. On both, enable the **App Groups**
   capability and select `group.<prefix>`.

## 4. App Store Connect

1. Create a new app record using the bundle ID `<prefix>`.
2. Users and Access, Integrations, App Store Connect API: create a key. Role: start with **Admin**, because
   cloud-managed signing may need it (verify; use **App Manager** if Apple's docs say it is enough). Download the
   `.p8` file once. Note the **Key ID** and **Issuer ID**.
3. TestFlight: add yourself as an internal tester.

## 5. GitHub repository settings

| Kind | Name | Value |
|------|------|-------|
| Variable | `KERN_BUNDLE_PREFIX` | your prefix |
| Variable | `IOS_BETA` | `true` once steps 1 to 4 are done (turns on the upload job) |
| Secret | `APPLE_TEAM_ID` | your Team ID |
| Secret | `ASC_KEY_ID` | the key's ID |
| Secret | `ASC_ISSUER_ID` | the issuer ID |
| Secret | `ASC_KEY_P8` | the full text of the `.p8` file, including the BEGIN and END lines |

## 6. First run (spike S6)

1. Push to `main`. The `build` job compiles unsigned and needs no account. Fix anything it reports.
2. With `IOS_BETA=true`, the `beta` job archives, signs and uploads. If signing fails, read the error. The usual
   suspects are the key's role, the App Group not attached to both App IDs, or cloud signing not allowed for
   your account. The fallback is `fastlane match` with a private certificates repository.
3. When processing finishes, install from TestFlight on the iPhone.

## 7. Enable the keyboard on the iPhone

Settings, General, Keyboard, Keyboards, Add New Keyboard, Kern. Then tap Kern in that list and turn on
**Allow Full Access**. The mic handoff and the debug log need it; typing does not.

## What Apple's documentation says about Full Access (checked 2026-12-07)

The sandbox for a custom keyboard disallows network access and prevents *writing* to the containing app's
shared group container; *reading* is permitted. Open access (Allow Full Access) enables both. So with Full Access
off the keyboard can read what the app wrote but cannot send commands or write logs, which is why the Phase 0
mic key and the debug log need it.
