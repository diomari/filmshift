# 09 — Release and pricing

## Pricing model: one-time payment

Two ways to do a one-time payment on Google Play:

| | A. Paid app (upfront price) | B. Free download + one-time unlock (in-app product) |
|---|---|---|
| Code | **None.** Play handles purchase and licensing. | Play Billing Library, purchase flow, entitlement caching, restore, acknowledgement, refund handling |
| Free tier | None (Play's refund window acts as a trial) | Yes — must decide what's free |
| Conversion | Lower installs, every install is a customer | More installs, conversion typically low single-digit % |
| Network | None — keeps "no data leaves your device" fully true | Needs Play Billing connectivity |
| Principle fit | Clean | Conflicts with "free users complete a real, clean result" unless the free tier is generous |

**Recommendation for v1: A, paid upfront.** Zero billing code fits the stability goal
and the privacy promise. Revisit B only if install volume is the problem after launch.
If B is chosen later: one non-consumable product, gate on export of custom LUTs +
glow (keep bundled LUTs + grain + export free and watermark-free).

Price: decide with `source/docs/LEGACY_SOURCE_OF_TRUTH.md` and `source/docs/pricing-strategy.md`
as input (both written for the subscription model; use only the market research parts) —
compare with other paid pro video tools on Play in your target markets. Use Play's
regional price templates.

Note: on Play a paid app can later be made free, but a free app can never be made
paid. Starting paid keeps both options open.

## Store listing

- Title: "Filmshift — Film Look & Grain" (≤ 30 chars).
- Positioning line: "The finishing step for videos you've already edited."
- Screenshots: before/after splits on real footage (rendered from the app), the Film shelf,
  Grain tab, export summary. Don't name film stocks or brands.
- Disclose: on-device processing, no account, no data collection.

## Play requirements checklist

- [ ] Target SDK = current Play requirement (36 at time of writing).
- [ ] Data safety form: "No data collected, no data shared."
- [ ] Privacy policy URL (required even with no data collection) — one static page.
- [ ] Foreground service declaration: type `mediaProcessing`, with the video justification Play asks for.
- [ ] `POST_NOTIFICATIONS` rationale (export progress).
- [ ] Content rating questionnaire.
- [ ] App signing by Google Play; upload key stored outside the repo.
- [ ] Release build: R8 on, `debuggable=false`, no logs of URIs.
- [ ] Internal testing → closed testing (Play requires 12 testers for 14 days on new personal
      developer accounts before production) → production.
- [ ] Pre-launch report clean (crashes, ANRs, accessibility).

## Crash visibility without breaking the privacy promise

- v1: **Android vitals in Play Console** (crashes, ANRs) — no SDK, no data from the app.
- In-app: an "Export diagnostics" button in About that writes a text file (device, Android
  version, GL renderer, encoder list, last error) the user can choose to share by email.
- Do **not** add Crashlytics/Sentry silently. If added later, make it opt-in and disclose it.

## Versioning

- `versionName` semver, `versionCode` monotonic integer.
- Tag every Play upload in git.
- Changelog in `CHANGELOG.md`, user-facing language.
