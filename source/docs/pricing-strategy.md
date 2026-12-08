# Filmshift Pricing and Packaging Plan

**Status:** Recommendation for launch planning  
**Prepared:** 2026-08-06  
**Market:** US baseline; localize through App Store and Google Play pricing tools  
**Objective:** Make Filmshift profitable without pricing it like a broad creator suite it does not yet replace.

> Prices below are recommendations to test, not guaranteed revenue forecasts. Competitor storefront prices, taxes, promotions, and regional offers change frequently.

## 1. Executive recommendation

Launch Filmshift as an **affordable specialist film-finishing editor**, not as a cheaper CapCut clone.

### Recommended launch prices

| Package | US price | Purpose |
|---|---:|---|
| **Free** | $0 | Prove output quality and build trust |
| **Pro Monthly** | **$4.99/month** | Low-commitment option for occasional projects |
| **Pro Annual** | **$29.99/year** | Default/best-value plan; $2.50/month equivalent |
| **Pro Lifetime** | **$59.99 one-time** | Own the on-device editor; excludes future cloud/AI services |
| **Founding Lifetime** | **$39.99–$49.99 one-time** | Limited beta/launch offer for the first cohort only |

**Primary recommendation:** emphasize **$29.99/year**, show monthly second, and place Lifetime under “Other options.” Do not offer a weekly subscription.

This places Filmshift above bargain utility pricing but below mainstream creator suites. It is close enough to InShot to feel affordable, while the deeper color workflow supports a specialist premium. The current product is too narrow and too early to justify the $60–$120 annual range of KineMaster, CapCut, Videoleap, Adobe Express, or Canva.

### Planned price step-up

Raise new-customer pricing to **$5.99/month, $34.99/year, and $69.99 lifetime** only after all of the following are true:

1. Release signing and store readiness are complete.
2. The required real-device matrix passes, including a Snapdragon/midrange device.
3. HLG behavior and preview/export color parity are resolved and documented.
4. At least two meaningful Pro additions ship, such as halation, LUT folders, batch export, grain plates, or better before/after comparison.
5. Refund, renewal, and support data show the current plans deliver sustainable margins.

Grandfather existing annual subscribers while their subscription remains active.

## 2. Why this price fits the current app

Filmshift already has a credible specialist workflow:

- Persistent project library and thumbnails.
- Multi-clip import, reorder, non-destructive trim, split, delete, and undo.
- Live playback/scrubbing, fullscreen preview, and press-and-hold grade bypass.
- Sixteen bundled film LUTs, including four skin-first Portrait looks, and custom `.cube` architecture.
- Exposure, procedural grain, saturation, vibrance/skin protection, RGB gamma, selective hue controls, filmic tone curve, white balance, and split toning.
- Source/1080p/4K export, H.264/H.265 selection, progress/cancel, MediaStore save, and Android sharing.
- Offline operation with no Internet permission.
- Shared preview/export effects path and grain-aware export bitrate behavior.

Relevant implementation references include `README.md:81-112`, `EditorScreen.kt:86-307`, `Grade.kt:75-177`, `ExportSheet.kt:24-117`, and `AndroidManifest.xml:1-5`.

However, it is not yet a general-purpose editor. Current gaps include multitrack/PIP, transitions, text/captions, serious audio editing, speed controls, keyframes, stabilization, transform/canvas tools, masking/chroma key, templates, stock media, AI, cloud sync, collaboration, iOS, and desktop/web. The repository also describes version 0.1.0, debug release signing, incomplete device coverage, failed HLG export, and a missing preview/export parity assertion (`README.md:26-35,115-126`; `docs/device-matrix.md:1-89`).

**Pricing implication:** charge for the depth and reliability of the finishing workflow, but do not price as if Filmshift already has the breadth of CapCut, Canva, or LumaFusion.

## 3. Recommended packages

### Free — “Finish a real video before paying”

Include:

- No ads while editing.
- No watermark.
- Clean H.264 export up to 1080p.
- Unlimited project duration and no forced export countdown.
- Core import, playback, trim, split, reorder, delete, and undo.
- Three bundled looks.
- Basic exposure, saturation, and grain intensity.
- One custom project active at a time, or up to three saved projects.
- Clear preview of Pro controls on sample footage, without deceptive export traps.

Do **not** use watermark removal as the main upgrade reason. VN and Adobe Premiere mobile already set a strong free/no-watermark expectation.

### Pro — subscription or Lifetime entitlement

Include all on-device editing features:

- Unlimited saved projects.
- All sixteen bundled film looks, including the four-look Portrait collection.
- Custom `.cube` LUT import and future LUT organization.
- Full Light, Color, Tone, Balance, and Grain controls.
- 4K export where the device supports it.
- H.265/HEVC export where supported.
- Full-resolution before/after review.
- Saved custom looks/presets when implemented.
- Future deterministic, on-device Pro tools such as halation, LUT folders, grain plates, batch export, scopes, and LUT keyframes.
- Priority access to compatibility fixes and new on-device tools.

The monthly, annual, and lifetime products should unlock the **same current on-device feature set**. The user is choosing payment cadence, not an intentionally confusing tier hierarchy.

### Optional add-ons, later

Only add these when the corresponding product exists:

- **Curated look packs:** $2.99–$4.99 one-time per pack; included in Annual while subscribed only if licensing permits.
- **Creator/artist packs:** use transparent revenue sharing rather than claiming every pack is proprietary.
- **Cloud backup/sync:** a separate renewable plan because storage creates recurring cost.
- **AI tools:** credits or usage packs sold separately; never include “unlimited AI” in Lifetime.

Do not launch add-ons merely to make the price sheet look larger.

## 4. Competitive benchmark

Verified US price points as of 2026-08-06:

| App | Representative verified pricing | Pricing lesson for Filmshift |
|---|---:|---|
| InShot | $4.99/mo, $19.99/yr, $49.99 lifetime | Affordable all-in-one floor; Filmshift needs specialist value to price above its annual plan. |
| VN | Free/no watermark; listed Pro and credit SKUs | A clean free export is a trust baseline. |
| KineMaster | $8.99/mo, $59.99/yr | Broader multitrack/assets/cloud package supports a higher annual price. |
| PowerDirector | Multiple listed monthly and annual SKUs, roughly $5.99–$18.99/mo and $34.99–$79.99/yr | Avoid confusing catalog sprawl and unclear cohorts. |
| Adobe Premiere mobile | Core editing and unlimited 4K free; listed $7.99/mo or $69.99/yr for storage/AI value | Do not make export quality the only paid value. |
| Videoleap | $10/mo or $70/yr on official web pricing | Layer/AI/content breadth supports mid-market pricing. |
| LumaFusion | $29.99 base one-time; $9.99/mo or $69.99/yr Creator Pass | One-time ownership works for deterministic editing; recurring content belongs in a subscription. |
| CapCut | Listed $9.99 Standard and $19.99 Pro monthly; $89.99 annual SKU | Filmshift should not charge suite pricing before offering suite breadth. |
| Canva Pro | $14.99/mo, $119.99/yr | Broad design, brand, stock, collaboration, cloud, and AI justify a high suite price. |
| Splice | Visible $9.99 weekly-with-trial SKU among catalog offers | High weekly renewals may convert, but damage affordability and trust positioning. |

Market pattern: low annual plans cluster around $20, specialist/broader editors around $60–$70, and full creator suites around $90–$120. The recommended **$29.99 annual** deliberately occupies the space between low-cost utility and broad subscription editor.

## 5. Profitability model

Filmshift’s current offline/on-device design keeps marginal infrastructure cost low. Its major costs are engineering, device QA, color correctness, codec support, customer support, and future iOS development—not per-export cloud compute.

### Store-fee assumptions

- Apple Small Business Program: generally 15% for eligible developers under its conditions.
- Apple standard subscription proceeds can differ by subscriber tenure and program eligibility.
- Google Play subscription fee schedules vary by program, region, billing route, and the June 30, 2026 changes.
- Taxes, refunds, foreign exchange, and payment rules must be modeled from actual store proceeds.

For conservative planning, calculate every package twice:

1. **Expected case:** 15% store fee and observed refunds.
2. **Stress case:** 30% store/billing impact plus a 5% refund reserve.

### Illustrative net proceeds

The following uses a simple 15% store fee and 5% refund reserve, before fixed operating costs and taxes:

| Plan | Sticker price | Approximate proceeds |
|---|---:|---:|
| Monthly | $4.99 | **$4.03 per paid month** |
| Annual | $29.99 | **$24.22 per paid year** |
| Lifetime | $59.99 | **$48.44 once** |

Formula: `price × 0.85 × 0.95`.

At this assumption, annual break-even subscriber count is approximately:

`annual fixed operating cost ÷ $24.22`

Examples:

- $30,000 annual fixed cost → about **1,239 annual subscribers**.
- $60,000 annual fixed cost → about **2,477 annual subscribers**.
- $120,000 annual fixed cost → about **4,955 annual subscribers**.

These are not full business forecasts: they exclude acquisition cost, mixed plans, renewals, taxes, support variation, and one-time buyers. Use actual net store proceeds once available.

### Required guardrails

- Target at least **60% contribution margin** in the expected case and **40%** under stressed usage/fees.
- Keep a 5% initial refund/chargeback reserve until cohorts establish a better number.
- Do not scale paid acquisition until conservative 12-month contribution LTV is at least **2× CAC**; prefer 3×.
- Target acquisition payback within **6–9 months**.
- Treat annual cash as partly unearned revenue reserved for a year of updates/support.
- Track support hours and device-specific failures by paid cohort.
- If cloud or AI ships, cap P90 variable cost to no more than **25–30% of net proceeds** and sell transparent top-ups.

## 6. Launch and paywall plan

### Phase 0 — private beta

- Keep the app free while export correctness and device compatibility are still being validated.
- Recruit 30–100 target users who shoot log footage and understand LUT workflows.
- Ask willingness-to-pay questions only after they export a real result.
- Measure successful import, first preview, first completed export, export failure reason, and repeat project creation.

### Phase 1 — paid Android launch

- Offer Free, $4.99 monthly, $29.99 annual, and limited $39.99–$49.99 Founding Lifetime.
- Default paywall selection to Annual, but prominently display the **total $29.99/year**, not only “$2.50/month.”
- Let users import, edit, and complete at least one clean export before showing a full-screen paywall.
- Show contextual Pro prompts only when users select custom LUT import, advanced grading, 4K, HEVC, or exceed the free saved-project limit.
- Do not use fake countdowns, preselected weekly plans, hidden export locks, or surprise watermarks.

### Phase 2 — validation over 90–180 days

Track by acquisition channel, country, device class, and plan:

- Install → first import → first preview → first successful export.
- Paywall view → purchase.
- Trial start, trial cancellation timing, and trial-to-paid conversion if a trial is tested.
- First monthly renewal and annual refund/cancellation timing.
- 90/180-day contribution LTV per install.
- Refunds, chargebacks, billing recovery, and support contacts.
- Export failure and compatibility rates for free versus paid users.
- Monthly-to-annual migration and Lifetime cannibalization.

Start with **no trial** because the Free tier already demonstrates the product. If conversion is weak but activation is strong, test one transparent **7-day Pro trial** against no trial. Do not test several price, trial, and packaging changes simultaneously.

### Phase 3 — iOS and product expansion

- Revalidate willingness to pay on iOS; do not assume Android conversion transfers directly.
- Raise list pricing only after the product and reliability milestones in Section 1 are met.
- Keep Lifetime limited to on-device editing. Offer cloud/AI separately if introduced.
- Consider a $39.99–$44.99 annual “Pro Plus” only after recurring-value features such as synced presets, cloud backup, licensed monthly look drops, or meaningful ongoing services exist.

## 7. Regional pricing

- Use Apple/Google generated local equivalents as the first control.
- Test purchasing-power adjustments by meaningful region clusters rather than applying one USD conversion worldwide.
- Compare **net revenue per install and contribution LTV**, not sticker price or conversion alone.
- Avoid underpricing regions where taxes, refunds, support, or future compute erase margin.
- Keep package names and entitlements consistent across regions; change price, not trust.

## 8. Product roadmap tied to pricing power

### Needed before accepting money

1. Production signing and store release pipeline.
2. Clear privacy policy, purchase terms, restore-purchase flow, and entitlement recovery.
3. Required device-matrix coverage and honest compatibility messaging.
4. Reliable crash/error analytics that respects the offline/privacy positioning and is opt-in or clearly disclosed.
5. HLG policy resolution and preview/export parity validation.
6. Billing tests for upgrade, renewal, cancellation, refund, reinstall, and offline entitlement grace periods.

### High-value next features

Prioritize improvements that strengthen the finishing niche before copying generic social editors:

1. Saved custom looks and LUT folders.
2. Video scopes: waveform, vectorscope, and histogram.
3. Better split-screen before/after comparison.
4. Halation and higher-quality grain options.
5. Batch apply/export and reusable delivery presets.
6. More robust HDR/log input handling and device compatibility.
7. iOS parity.

Only after these should the roadmap chase broad-editor features such as titles, captions, transitions, multitrack compositing, and template marketplaces—unless user research clearly shows they block retention.

## 9. Final recommendation

Ship a trustworthy Free tier and sell **Filmshift Pro at $4.99 monthly, $29.99 annually, or $59.99 lifetime**. Use a limited **$39.99–$49.99 Founding Lifetime** offer to reward early adopters, but do not leave the discounted price permanently available.

The profitable position is not “the cheapest mobile editor.” It is:

> **A private, on-device film-finishing studio with honest pricing and color controls serious shooters can trust.**

This position supports a price above bargain editors while remaining far below broad creator suites. Profitability should come from converting the right specialist users, disciplined device/support costs, and clear paid value—not watermarks, weekly subscriptions, or deceptive export gates.

## 10. Sources

Accessed 2026-08-06 unless noted.

### Competitor pricing and packaging

- [CapCut US App Store](https://apps.apple.com/us/app/capcut-photo-video-editor/id1500855883)
- [CapCut Standard vs Pro](https://www.capcut.com/help/capcut-standard-vs-pro)
- [InShot US App Store](https://apps.apple.com/us/app/inshot-video-editor/id997362197)
- [VN](https://vlognow.me/) and [VN credits](https://vlognow.me/help/others/credits/)
- [KineMaster 2026 short-form editor comparison](https://www.kinemaster.com/blog/short-form-editors-2026)
- [PowerDirector US App Store](https://apps.apple.com/us/app/powerdirector-ai-video-editor/id1473574597)
- [Adobe Premiere mobile](https://www.adobe.com/products/premiere/app.html)
- [Adobe Express pricing](https://www.adobe.com/express/pricing)
- [Splice trial information](https://support.spliceapp.com/hc/en-gb/articles/4403684258961-Can-I-try-Splice-without-paying)
- [Videoleap pricing](https://www.videoleapapp.com/video-editing-tools)
- [LumaTouch purchases](https://luma-touch.com/purchase/)
- [Canva pricing](https://www.canva.com/en/pricing/)

### Store economics and subscription design

- [Apple App Store Small Business Program](https://developer.apple.com/app-store/small-business-program/)
- [Apple auto-renewable subscriptions](https://developer.apple.com/app-store/subscriptions/)
- [Apple introductory offers](https://developer.apple.com/help/app-store-connect/manage-subscriptions/set-up-introductory-offers-for-auto-renewable-subscriptions/)
- [Google Play service fees](https://support.google.com/googleplay/android-developer/answer/112622?hl=en)
- [Google Play subscriptions](https://support.google.com/googleplay/android-developer/answer/140504?hl=en)
- [RevenueCat State of Subscription Apps 2026](https://www.revenuecat.com/state-of-subscription-apps/)
- [RevenueCat AI subscription pricing guidance](https://www.revenuecat.com/blog/growth/ai-subscription-app-pricing)

### Caveats

App Store IAP catalogs may include legacy, promotional, regional, or A/B-tested SKUs and do not guarantee the offer every new user receives. Verify competitor checkout screens again immediately before setting production prices. This document is a product and financial planning recommendation, not tax, accounting, or legal advice.
