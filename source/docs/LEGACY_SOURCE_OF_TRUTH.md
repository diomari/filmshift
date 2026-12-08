# Filmshift: Product, Brand, and Go-to-Market Source of Truth

**Document owner:** Product leadership  
**Status:** Canonical  
**Version:** 1.1  
**Last updated:** 2026-08-28  
**Primary launch platform:** Android  
**Product category:** Mobile film-simulation and video-finishing editor

> This document is the authoritative reference for product strategy, marketing, branding, partnerships, pricing, content, support, roadmap communication, and other cross-functional initiatives concerning Filmshift.

---

## 1. How to use this document

### 1.1 Authority and precedence

When another document conflicts with this one:

1. **Current application behavior and verified test evidence** determine what the product can truthfully claim today.
2. **This document** determines product positioning, brand strategy, approved messaging, packaging, and initiative priorities.
3. Technical plans such as `project.md` determine implementation intent where they do not conflict with current code or this document.
4. Supporting documents under `docs/` provide detail but are not independently authoritative.

Do not publish a marketing claim simply because it appears in a plan. Claims must use the maturity labels below.

### 1.2 Maturity labels

| Label | Meaning | External use |
|---|---|---|
| **Available** | Implemented and usable in the current Android application | May be marketed accurately |
| **Verified** | Available and validated by automated tests and/or named real-device evidence | May be used as a stronger proof point |
| **Beta** | Implemented but still undergoing compatibility or correctness validation | Must be qualified as beta |
| **Planned** | Prioritized but not yet available | Roadmap only; never describe as current |
| **Exploratory** | Under consideration with no delivery commitment | Internal discussion only |
| **Unsupported** | Explicitly outside current scope | Never imply support |

### 1.3 Naming

The product and brand name is **Filmshift**. Use this capitalization everywhere. The lowercase wordmark, **filmshift**, is a visual logo treatment, not the grammatical product name.

Older references to “Emulsion” or language describing Filmshift as a placeholder are obsolete.

### 1.4 Revision history

| Version | Date | Summary |
|---|---|---|
| 1.0 | 2026-08-12 | First canonical consolidation. |
| 1.1 | 2026-08-28 | Records the built-in preset system (25 presets across Base and Filmic), preset lineage, the consolidated **Look** tab, the welcome/first-run screen, the filmstrip project list, batch Auto Base on import, import rotation inference, the actor-based persistence layer, and the 2026-08-13 performance tranche. Adds the free-tier preset-gating gap. |

### 1.5 Working-tree caveat

Some behavior described below is implemented in the repository working tree but not yet committed — most notably the consolidated **Look** tab. Items in that state are marked **In progress (uncommitted)** and must not be marketed until they land and ship in a build.

---

## 2. Product definition

### 2.1 One-sentence definition

**Filmshift is a private, on-device mobile finishing studio that turns phone-shot log or standard video into a polished, filmic deliverable with precise color, grain, and optical effects.**

### 2.2 Short description

Filmshift helps mobile filmmakers finish footage without moving to a desktop. Users import one or more clips, trim and arrange them, choose or import a LUT, refine light and color, add procedural grain and film-inspired effects, compare the result live, and export a high-quality MP4.

### 2.3 Core promise

> **Film simulation built for motion.**

Filmshift is not a photo-filter app applied to video and is not a general-purpose social editor. It is designed around motion footage, live preview, deterministic rendering, color-aware workflows, and export settings that preserve the look the user created.

### 2.4 Supporting promise

> **Precise color. Filmic tones. Pro results.**

Use this as supporting brand language, not as an unqualified engineering guarantee. Until preview/export parity is fully resolved and automatically gated, “precise color” expresses product intent and workflow design rather than certified color accuracy.

### 2.5 Product principles

1. **Finish, do not distract.** Every feature must help footage become a graded, deliverable video.
2. **Show the real result.** Editing is live and visual. The preview should remain unobstructed while controls are active.
3. **Preserve intent.** Editing is non-destructive, settings remain adjustable, and effect bypass does not erase values.
4. **Respect serious shooters.** Use accurate terminology, warn about likely log/LUT mismatches, and never block informed creative choices.
5. **Protect image judgment.** The editor UI is dark, restrained, and desaturated so interface color does not bias grading decisions.
6. **Be honest about hardware.** Codec, HDR, resolution, and bitrate limitations must be disclosed rather than hidden.
7. **Keep media private.** Editing and rendering happen on device. Network access is limited to purchase and entitlement infrastructure unless the product strategy explicitly changes.
8. **Earn trust before monetizing depth.** Free users should be able to complete a real, clean, watermark-free result.

---

## 3. Market problem and opportunity

### 3.1 The problem

Creators increasingly shoot high-quality footage on phones, often using advanced camera applications and log-like profiles. Their finishing options are poor:

- Desktop color tools are powerful but interrupt a mobile workflow.
- General mobile editors prioritize templates, captions, social effects, and multitrack breadth over color and grain quality.
- Basic filter apps provide fast looks but little control, weak motion consistency, and limited export transparency.
- LUT workflows frequently fail because users apply a creative LUT to unconverted log footage, or a conversion LUT to already-normalized Rec.709 footage.
- Fine procedural grain is easily destroyed by low mobile export bitrates.
- Preview and export pipelines can diverge, making the editing view untrustworthy.

### 3.2 The opportunity

Filmshift occupies the space between simple video filters and desktop color software: a focused mobile tool for creators who care about the final image but do not need a full editing suite.

### 3.3 Strategic wedge

The initial wedge is **Android filmmakers using advanced phone-camera workflows**, including MotionCam Pro users and creators working with DJI, Fujifilm, Apple Log, and standard non-log footage through imported media.

The product wins by being:

- More focused and color-conscious than general mobile editors.
- More controllable than filter apps.
- Faster and more accessible than a desktop round trip.
- Private and deterministic rather than cloud-dependent.

### 3.4 Competitive frame

Filmshift should be compared to specialist finishing tools, not positioned as a replacement for CapCut, Canva, Premiere, Resolve, or LumaFusion.

**Approved frame:**

> Filmshift is the mobile finishing step after capture and before delivery.

**Disallowed frame:**

> Filmshift does everything a full video editor does.

---

## 4. Audience

### 4.1 Primary audience: mobile cinematographers

Creators who shoot intentionally on a phone using apps such as MotionCam Pro or device-native log modes. They understand exposure, LUTs, log, Rec.709, grain, and codec tradeoffs at least at a working level.

**Context:** They are reviewing or finishing footage on the same mobile device, often away from a desktop.

**Primary job:** “Help me turn this technically flat or digital-looking footage into a coherent filmic video I can confidently share or deliver.”

**Needs:**

- Fast import and live visual feedback.
- Reliable log conversion and creative LUT organization.
- Subtle, adjustable grain and optical texture.
- A trustworthy preview.
- High-quality export with understandable tradeoffs.
- No cloud upload requirement for media.

### 4.2 Secondary audience: creator-filmmakers

Video creators who shoot standard footage but want a premium cinematic finish without learning desktop color software.

**Primary job:** “Give my footage a consistent film-inspired look without burying me in a general editor.”

### 4.3 Tertiary audience: color-curious enthusiasts

Users learning film emulation who value guided terminology, category-based controls, before/after comparison, and bundled looks.

### 4.4 Not the primary audience

- Template-first social creators looking for captions, stickers, trends, or AI generation.
- Professional post-production teams requiring scopes, calibrated monitoring, interchange, collaboration, or multitrack timelines today.
- Users expecting RAW development inside the app.
- Users seeking desktop or web editing in v1.

### 4.5 User sophistication

Filmshift should be approachable but never patronizing. Use recognized color and finishing terms, supplemented by concise explanations where a setting has a non-obvious consequence.

---

## 5. Brand strategy

### 5.1 Brand essence

**Modern film simulation for motion.**

### 5.2 Positioning statement

For mobile filmmakers who want digital footage to feel intentional and filmic, Filmshift is an on-device video-finishing studio that combines log-aware LUT workflows, precise tonal controls, procedural grain, and film-inspired optical effects in a focused mobile editor. Unlike general editing suites or one-tap filter apps, Filmshift is built around image finishing, live motion preview, privacy, and export quality.

### 5.3 Brand personality

- **Cinematic:** grounded in image craft, not cinema clichés.
- **Precise:** clear settings, honest behavior, and controlled output.
- **Modern:** designed for current mobile capture and delivery workflows.
- **Premium:** calm, intentional, and well-made rather than ornate.
- **Minimal:** focused scope and restrained interface.
- **Technical but creative:** credible to experts without becoming sterile.
- **Motion-first:** always distinguish video behavior from still-photo filtering.

### 5.4 Emotional outcome

Users should feel:

- In control of the image.
- Confident that the result is intentional.
- Calm rather than overwhelmed.
- Close to the tactile character of film without being sold nostalgia as science.
- Proud that a serious finish was completed entirely on mobile.

### 5.5 Brand archetype

Filmshift combines **The Creator** with **The Expert**. Creativity leads; technical credibility supports it.

### 5.6 Anti-positioning

Filmshift is not:

- A fake-vintage novelty app.
- A collection of loud filters.
- A social template engine.
- An AI content generator.
- A desktop color suite compressed into a phone.
- A subscription trap built around watermark removal.
- A brand that implies every digital effect perfectly reproduces a specific physical stock.

---

## 6. Messaging system

### 6.1 Message hierarchy

1. **Outcome:** Make mobile footage feel filmic.
2. **Method:** Purpose-built color, grain, and optical finishing controls.
3. **Workflow:** Import, shape the look live, and export on device.
4. **Trust:** Private media workflow, honest export behavior, and no watermark in the intended free offer.
5. **Depth:** Built-in Base and Filmic presets, log-aware LUT categories, custom `.cube` import, selective grading, and film effects.

### 6.2 Approved headline options

- **Film simulation built for motion.**
- **Finish your footage, not your patience.**
- **A filmic finish, entirely on your phone.**
- **From log to finished, without the desktop round trip.**
- **Color, grain, and motion in one focused studio.**

### 6.3 Approved supporting copy

- “Import your footage, shape the look in motion, and export a finished MP4 without uploading your media.”
- “Organize LUTs by capture workflow, then refine light, color, grain, bloom, diffusion, and halation.”
- “Start from one of 25 built-in presets, then keep adjusting underneath it.”
- “Non-destructive controls keep every decision adjustable.”
- “Grain-aware export settings help preserve texture instead of compressing it into mush.”
- “Built for creators who know the difference between a quick filter and a finished image.”

### 6.4 Elevator pitch

Filmshift is a focused mobile video-finishing app for creators shooting log or standard footage. It brings LUTs, tonal shaping, selective color, procedural grain, bloom, diffusion, and halation into one live, on-device workflow. It is designed to help a clip become a polished deliverable, not to become another overloaded social editor.

### 6.5 Boilerplate

**Filmshift is a mobile film-simulation and video-finishing studio built for motion. The Android-first app helps creators import and arrange footage, work with bundled or custom `.cube` LUTs, refine light and color, add procedural grain and film-inspired optical effects, and export a polished MP4 on device. Filmshift is designed for focused finishing, with non-destructive editing, live preview, and a private media workflow.**

### 6.6 Voice and tone

**Voice:** confident, concise, informed, honest, creative.

**Do:**

- Explain cause and consequence.
- Prefer concrete language: “45 Mbps minimum for grain” over “ultra quality.”
- Use film terminology accurately.
- Admit device limitations directly.
- Let visual results carry the emotional promise.

**Do not:**

- Use hype such as “Hollywood-grade,” “cinematic magic,” or “perfect film emulation.”
- Claim laboratory accuracy without validation.
- Shame users for not understanding log.
- Overuse technical jargon in first-touch marketing.
- Describe planned features in present tense.
- Use fake urgency, countdowns, or deceptive pricing language.

### 6.7 Terminology

| Prefer | Avoid |
|---|---|
| filmic | cinematic magic |
| look | filter pack, when referring to a complete grade |
| preset | preset pack or filter, when referring to a saved complete look |
| log conversion | fix flat footage |
| standard / Rec.709 | normal, when technical precision matters |
| grain | noise |
| finish / finishing | edit everything |
| on-device | offline, unless entitlement networking is clearly disclosed |
| before/after | original/fixed |

---

## 7. Visual identity

### 7.1 Logo

The primary lockup combines:

- A stacked horizontal gradient symbol that suggests motion, layered transforms, and shifting tones.
- The lowercase `filmshift` wordmark.
- A dark presentation surface.

Approved variants:

1. Primary symbol and wordmark lockup.
2. Compact stacked lockup.
3. Full-color standalone symbol.
4. Monochrome symbol.
5. App icon inside a dark rounded-square container.

Maintain clearspace equal to at least one “F” unit around the complete mark.

Never stretch, rotate, recolor arbitrarily, outline, shadow, or place the logo over visually noisy low-contrast imagery.

### 7.2 Brand palette

| Role | Token | Hex |
|---|---|---|
| Violet | `filmshift-violet` | `#6A5CFF` |
| Pink | `filmshift-pink` | `#FF66C7` |
| Orange | `filmshift-orange` | `#FF9E3D` |
| Yellow | `filmshift-yellow` | `#FFD166` |
| Mint | `filmshift-mint` | `#2FD4B7` |
| Blue | `filmshift-blue` | `#4A8CFF` |
| Brand background | `filmshift-bg` | `#0B0D14` |

### 7.3 Gradient

The brand gradient moves horizontally through violet, blue, mint, yellow, orange, and pink. Use it for identity moments, launch assets, logo applications, and selective marketing emphasis. It must not dominate grading controls or surround footage in a way that biases color perception.

### 7.4 Product UI color strategy

The editor uses a restrained, dark, low-chroma interface. Current UI neutrals are near-black and warm-gray rather than pure black or white. The editing surface should disappear around the footage.

Rules:

- Keep controls desaturated.
- Reserve brighter treatment for primary actions, selected states, and status.
- Dim interface regions outside the preview while a bottom panel is active.
- Never dim the preview itself during look adjustment.
- Hide preview overlay icons while a panel is active.
- Use the full brand gradient sparingly in the editor.

### 7.5 Photography and video direction

Marketing imagery should demonstrate motion and tonal transformation, not generic camera lifestyle photography.

Prioritize:

- Before/after frames from the same shot.
- Skin, sky, practical lights, foliage, night streets, and highlight rolloff.
- Real mobile capture contexts.
- Motion sequences where grain and halation remain temporally coherent.
- UI shown around real footage, with the image remaining dominant.

Avoid:

- Overprocessed orange-and-teal clichés.
- Fake film borders, dust, scratches, or sprocket holes unless demonstrating an actual product feature.
- Images that imply unsupported camera capture or RAW development.
- Desktop hardware in Android-first launch messaging.

### 7.6 Typography

Use a clean contemporary sans-serif for product and marketing UI. Product surfaces may use the native/system stack. Hierarchy should come from scale, weight, spacing, and contrast rather than decorative typefaces.

### 7.7 Motion language

Motion should communicate transformation and state:

- Before/after reveals.
- Layer shifts that echo the brand mark.
- Controlled horizontal transitions.
- Fine grain movement and subtle light bloom.

Avoid bounce, elastic motion, gratuitous parallax, or animation that delays access to the editing task.

---

## 8. Product experience

### 8.1 End-to-end user journey

1. **Arrive at the welcome screen.** A full-bleed image behind the brand slogan and a single primary action.
2. **Open the project library.** View saved projects as a filmstrip list with thumbnails, clip count, duration, and date.
3. **Create a project.** Enter a title and choose source, 16:9, 9:16, or 1:1 framing as supported by the current creation flow.
4. **Import media.** Select one or more videos through Android’s system picker/files workflow. Container rotation is honored per clip, and a multi-clip import offers batch Auto Base.
5. **Arrange and trim.** Select clips, scrub, reorder, trim, split, delete, and undo.
6. **Set the canvas.** Adjust project framing and selected-clip rotation non-destructively.
7. **Build the look.** Apply a preset, choose/import a LUT underneath it, then refine Light, Grain, Color, Balance, Tone, and Effects.
8. **Compare.** Use press-and-hold bypass, split comparison, or fullscreen review.
9. **Apply selectively or broadly.** Use panel-level Apply to all actions where provided.
10. **Export.** Choose supported resolution and codec, monitor progress, cancel if needed, save to Android media storage, and share.

### 8.2 Welcome and first run

**Available:** a welcome screen presenting a full-bleed background image, the slogan **“Film simulation built for motion,”** the supporting line “Turns flat log footage into graded, cinematic film — instantly,” and a single start action.

The background is designed to support either a looping muted video or a static photograph. The video path exists in code but is currently pinned off (`VideoEnabled = false`), so the shipped experience is the static fallback image, with automatic fallback to the image if a video ever fails to load. `scripts/set-welcome-photo.sh` regenerates that image as an optimized WebP.

Marketing may show the welcome screen. Do not describe a motion welcome reel as current behavior while the video path is pinned off.

### 8.3 Project library

**Available:**

- Persistent projects.
- Project titles and thumbnails.
- Creation dates/update state in the model.
- Star state in the model and related project organization behavior.
- Free-tier saved-project limit enforcement.
- **Filmstrip list layout:** a single-column list where each project is a film-frame row — full-bleed thumbnail on one side, a dark rebate panel with punched sprocket holes on the other. Rows use rounded corners and a thin outline border consistent with the dark editor palette.
- **Per-project metadata line:** clip count, total timeline duration, and creation date (`“12 clips • 1:42 • Aug 14”`). Duration is formatted `m:ss`, extending to `h:mm:ss` past an hour.
- Starred-first ordering, star toggle on the thumbnail, and an options menu for delete.

The filmstrip treatment is the canonical project-library look and is an approved marketing surface: it expresses the film-simulation brand without claiming a rendering behavior.

### 8.4 Timeline and structural editing

**Available:**

- Multi-clip import.
- Single-track sequencing.
- Tap to select and move the playhead.
- Drag playhead to scrub.
- Scroll the timeline independently.
- Long-press and drag to reorder.
- Non-destructive in/out trimming.
- Split at playhead.
- Delete with undo.
- Per-clip audio enable/mute and linear volume.
- **Container rotation on import:** each clip carries its own source rotation tag, so an upright phone recording renders upright without the user touching the rotate control.
- **Batch rotation inference:** rotating the first clip of an import batch applies the same correction to the untagged clips in that batch and is remembered for the next import, so a sideways-held device is corrected once per device/mount rather than once per clip.
- **Responsive scrub:** the playhead tracks the pointer immediately while decoder seeks are conflated to at most 30 Hz, with one exact seek landed when the gesture completes.
- **Single-commit reorder:** dragging updates a local visual order and commits one move on release, so a drag causes at most one preview rebuild.

**Unsupported in v1:** multitrack video, picture-in-picture, transitions, text, captions, stickers, speed ramps, keyframes, advanced audio mixing, and compositing.

### 8.5 Preview and comparison

**Available:**

- Live video preview with look changes.
- Playback and scrubbing.
- Fullscreen preview.
- Hold-to-bypass comparison.
- Vertical/horizontal split comparison modes.
- Buffering feedback.
- Preview controls hidden while a grading panel is active.
- Surrounding interface dimmed while the preview remains undimmed.

### 8.6 Bottom-panel interaction system

Every editor panel follows the same design:

- Horizontally scrollable category tabs.
- A category icon or brand initial.
- One or two primary controls visible per category wherever practical.
- Vertical scrolling inside a category on smaller screens.
- Flat panel geometry without a decorative top radius.
- Consistent reset and Apply to all placement.
- Compact sheet height that covers transport controls while preserving the preview.

This pattern is canonical for future editor panels.

**Editor tabs:** Look, Light, Grain, Color, Balance, Tone, Effects.

> **In progress (uncommitted):** the former separate **Preset** and **LUT** tabs are being consolidated into one **Look** tab, on the reasoning that a preset is a saved look and a LUT is one field inside it. The consolidated panel stacks a lineage bar, the preset shelves, and a collapsible “Color transform” LUT slot, over a shared actions row (look bypass, reset, apply to all). Treat this as the intended design; do not present it in screenshots or store assets until it is committed and shipped.

### 8.7 Presets (saved looks)

A **preset** is a complete saved finishing configuration — LUT selection and intensity, light adjustments, grade, grain, and film effects — not merely a LUT choice. “Preset” is the in-product term; “look” remains the brand term for the result on screen.

**Available:**

- **Three preset collections** in the preset browser: **Custom**, **Base**, and **Filmic**.
- **25 built-in presets**, all app-wide and reusable across projects:
  - **Base (6):** Standard, Clean Bright, Low Key, Soft Latitude, Hard Light, Available Light. These are exposure/tone/grain starting points with no LUT — a neutral foundation to build on.
  - **Filmic (19):** Sunset, Lagoon, Twilight, Golden 35, Kinetic, Teal Noir, Chrome Heat, Desert Matte, Bleach Bypass, Rose Editorial, Afterlight, Warm Window, Clean Portrait, Super 8, Reversal 64, Documentary 16, Faded 70s, Nitrate Noir, Midnight 800. Each pairs a bundled LUT with tone, white balance, split tone, hue-band, grain, and — where the character calls for it — a single lightweight detail, bloom, diffusion, or halation chain.
- **Custom presets:** save the current clip’s look under a name, apply it to any clip, and delete it. Input transfer is deliberately excluded from a saved preset, because it describes source footage rather than a creative choice.
- **Preset lineage:** a clip remembers which preset it was last applied from. After further edits the panel still shows that preset by name with a **Modified** marker, and offers **Revert** (back to the preset) or **Save as new** (fork it into a custom preset). An exactly-matching preset is marked as selected; a modified one is marked as lineage.

**Approved language:** “25 built-in presets,” “one-tap film presets,” “Base and Filmic collections,” “every preset stays adjustable.” Filmic preset names are evocative, not claims of physical stock reproduction — never describe *Super 8*, *Reversal 64*, *Documentary 16*, or *Nitrate Noir* as emulating a named film stock.

### 8.8 LUT workflow

**Available:**

- Bundled `.cube` LUT shelf with generated previews — **16 bundled LUTs** today.
- Custom `.cube` import for Pro.
- LUT intensity.
- Clear LUT / None.
- Apply LUT and intensity to all clips without overwriting clip-specific grain, transfer tags, or other adjustments.
- Heuristic detection of log-conversion LUTs.
- Inline warning for likely input/LUT mismatch.
- One-tap declaration when input transfer is unknown.

LUT categories are:

| Category | Tab mark | Matching intent |
|---|---:|---|
| Standard | S | Creative or standard non-log/Rec.709 LUTs |
| Portrait | P | Skin-first creative LUTs for people and portraits on standard/Rec.709 footage |
| MotionCam | M | Android footage from MotionCam Pro, including MotionCam/MCRAW naming |
| DJI | D | DJI D-Log and D-Gamut conversion workflows |
| Fujifilm | F | Fujifilm/F-Log conversion workflows |
| Apple Log | A | Apple Log, iPhone log, and ProRes Log naming |
| Other Log | O | Log conversions not confidently assigned to the named workflows |

In the consolidated **Look** panel (in progress, uncommitted), the LUT browser is presented as a collapsible **Color transform** slot beneath the preset shelves, showing the active transform by name and thumbnail when collapsed. This makes the preset/LUT relationship visible rather than splitting it across two tabs. Category tabs, the log-footage declaration prompt, intensity, and `.cube` import all remain.

The bundled Portrait collection contains Skin Neutral, Warm Window, Rosé Editorial, and Afterlight Portrait. Portrait membership uses explicit Filmshift metadata; device/log grouping uses LUT metadata and filename heuristics plus general log-conversion detection. Categories are helpful organization, not a guarantee of technical compatibility. Marketing must not claim automatic camera-profile identification with perfect accuracy.

### 8.9 Light

**Available categories:**

- Auto Base: analyzes representative frames and proposes a conservative pre-LUT exposure, clamped to ±2 stops.
- Exposure.
- Filmic curve and contrast.
- Highlight rolloff and shadow depth.

Light settings can be reset and applied to all clips without replacing unrelated look settings.

**Batch Auto Base on import (Available):** importing more than one clip at once prompts the user to run Auto Base across the whole batch, with per-clip progress. It is offered, never assumed — the prompt can be dismissed, and a clip removed mid-batch or a single failure is skipped without stalling the rest. A single-clip import is left alone, because there is nothing to level it against; Auto Base there stays the explicit per-clip action on the Light panel.

**Approved language:** “Level a batch of clips in one step,” “Auto Base proposes a conservative starting exposure.” Do not describe it as automatic color correction or as an AI grade.

### 8.10 Grain

**Available:**

- Enable/bypass toggle that preserves tuned values.
- Intensity.
- Size.
- Roughness.
- Apply to all clips.
- Procedural, timestamp-driven motion behavior in the rendering design.

Grain is treated as a finishing layer after color transformation. Export bitrate policy raises the floor when grain is active because compression can erase fine texture.

### 8.11 Color

**Available categories:**

- Global saturation and vibrance.
- Skin protection.
- Red/green channel gamma.
- Blue channel gamma.
- Selective red, green, and blue saturation/hue shift.
- Selective red, green, and blue luminance.

### 8.12 Balance

**Available:** temperature and tint white-balance controls with reset.

### 8.13 Tone

**Available:**

- Shadow and highlight color choices.
- Split-tone strength.
- Split-tone balance.

### 8.14 Effects

**Available categories:**

- Detail: de-sharpen strength.
- Bloom: threshold, radius, and opacity.
- Diffusion: blur, glow, black lift, and opacity.
- Halation: threshold, radius, and opacity.

RGB tint controls are intentionally not exposed in the panel. Internal tint defaults remain part of rendering and saved-project compatibility. Halation defaults toward a warm red-orange characteristic.

Effects can be reset and applied to all clips.

### 8.15 Canvas

**Available:**

- Project-wide source, landscape, portrait, and square framing according to current canvas options.
- Non-destructive fit with black padding where required.
- Selected-clip rotation in 90-degree steps.
- Separation of source rotation metadata from user rotation.

### 8.16 Export

**Available on Android:**

- MP4 output.
- H.264/AVC.
- H.265/HEVC when the device reports encoding support and the user is entitled.
- Source-shaped, 1080-tier, and 2160/4K-tier resolution choices where supported.
- Project frame rate.
- Progress and cancellation.
- Save to Android media storage and sharing flow.
- Encoder fallback disclosure when requested dimensions or bitrate cannot be met.
- Grain-aware bitrate guidance and floors.

Current reference floors in the technical strategy include approximately 20 Mbps for 1080p24 without grain, 45 Mbps for 1080p24 with grain, and 100 Mbps for 4K24 with grain. Actual device encoders may fall short; the app must disclose that outcome.

---

## 9. Privacy, data, and trust

### 9.1 Media processing

Video editing, preview generation, LUT processing, project persistence, and export occur on device. Filmshift does not require users to upload source media to a Filmshift cloud service.

### 9.2 Network access

The Android application declares Internet permission solely for RevenueCat purchase, offering, customer-information, and entitlement synchronization. Therefore, use **“on-device media processing”** or **“your footage stays on device”** rather than claiming the entire app is fully offline.

### 9.3 Accounts and cloud

**Current:** no Filmshift account system, cloud project sync, collaboration backend, or media hosting.

### 9.4 Required public disclosures before paid launch

- Privacy policy describing RevenueCat data flow.
- Purchase terms/EULA.
- Subscription renewal and cancellation language.
- Google Play Data Safety disclosure.
- Restore-purchase and entitlement-recovery guidance.
- Support contact and refund-routing policy.

### 9.5 Trust rules

- No surprise watermark.
- No fake countdown.
- No hidden weekly plan.
- No claim that a device delivered requested resolution or bitrate when it did not.
- No claim that media is never networked without distinguishing media from purchase metadata.

---

## 10. Business model and packaging

### 10.1 Positioning

Filmshift should be sold as an affordable specialist finishing tool, not a discounted general editor.

### 10.2 Recommended launch pricing

| Package | Recommended US price | Role |
|---|---:|---|
| Free | $0 | Prove output quality and establish trust |
| Pro Monthly | $4.99/month | Flexible access for occasional users |
| Pro Annual | $29.99/year | Primary and best-value offer |
| Pro Lifetime | $59.99 one time | Ownership of current/future deterministic on-device tools |
| Founding Lifetime | $39.99–$49.99 one time | Limited early-cohort offer only |

Prices are strategy recommendations until matching store products are configured and verified. Regional storefronts, taxes, and experiments may vary.

### 10.3 Free tier

**Implemented limits:**

- Up to 3 saved projects.
- First 3 bundled LUTs.
- No custom `.cube` LUT import.
- H.264 export up to a 1080-pixel short side.

**Known gating gap:** the Base and Filmic preset shelves are not entitlement-gated. A free user can apply a Filmic preset whose recipe references a LUT that is otherwise locked in the LUT browser, which effectively routes around the three-LUT limit. Either the preset shelves must be gated to match, or the free-tier definition must be restated in terms of presets rather than LUT count. See §18. Until it is resolved, do not publish a Free/Pro feature matrix that describes bundled looks as limited to three.

**Brand commitment for Free:**

- No editing ads.
- No watermark as the primary upgrade gate.
- A user should be able to finish and export a real video.

### 10.4 Pro

Pro is intended to unlock:

- Unlimited saved projects.
- All bundled looks and presets.
- Custom `.cube` LUT import.
- Full Light, Color, Balance, Tone, Grain, and Effects depth.
- 4K/2160-tier export where supported.
- H.265/HEVC where supported.
- Advanced comparison and future deterministic on-device finishing tools.

Monthly, annual, and lifetime should unlock the same current on-device feature set. The difference is payment cadence, not capability fragmentation.

### 10.5 Trial strategy

Start with no trial because Free already demonstrates the workflow. If activation is strong and conversion is weak, test one transparent seven-day Pro trial against no trial. Do not change trial, price, and packaging simultaneously.

### 10.6 Future monetization boundaries

Potential later offers:

- Curated or creator look packs.
- Cloud backup/sync as a separately renewable service.
- Usage-based AI tools only if introduced.

Lifetime must not promise unlimited future cloud storage or AI compute.

---

## 11. Technology and architecture

### 11.1 Stack

- Kotlin Multiplatform.
- Compose Multiplatform UI.
- Android Media3/ExoPlayer/Transformer.
- OpenGL-based effects on Android.
- Kotlin serialization and local project persistence behind a single-owner save actor.
- RevenueCat KMP core for purchase infrastructure.
- Android API 29 minimum; compile SDK 36 in the current project configuration.

### 11.2 Modules

| Module | Responsibility |
|---|---|
| `core-model` | Projects, clips, looks, built-in presets, timeline mathematics, canvas, transfer advice, serialization, save coordination |
| `core-lut` | `.cube` parsing, validation, sampling, and log-conversion classification |
| `render` | Android preview/export, effects chain, shaders, HDR policy, bitrate policy |
| `composeApp` | Product UI, persistence wiring, media pickers, billing, editor and export flows |
| `shared-test` | Cross-module and golden-frame test infrastructure |
| `tools/lutgen` | Generation of bundled LUTs and preview assets |

### 11.3 Shared versus platform-specific

Kotlin Multiplatform shares UI, models, LUT logic, and business rules. It does **not** make the video engine automatically cross-platform.

- Android uses Media3, MediaCodec, and OpenGL.
- Planned iOS support requires AVFoundation and Metal/Core Image implementation.

Never estimate or market iOS as a trivial port.

### 11.4 Render order

The intended finishing order is:

1. Input handling and canvas transform.
2. Pre-LUT adjustments.
3. LUT/color grade.
4. Grain.
5. Film-inspired optical effects as configured by the effects chain.
6. Encode and mux.

Exact effect ordering is an engineering contract and must remain synchronized between preview and export.

### 11.5 Persistence

Project writes go through `ProjectSaveCoordinator`, an application-lifetime single-owner actor rather than a per-edit debounce job in the editor:

- `enqueue` is non-suspending and allocation-light on the editor hot path.
- The actor owns the quiet period, folds a burst of edits down to the newest revision, serializes deletion against writes, and retries bounded failures.
- Leaving the editor no longer blocks on a flush; the Android activity requests an urgent flush in `onStop` so the latest snapshot is handed over before the process becomes killable.
- Save state is published per project (`Idle`/`Dirty`/`Saving`/`Saved`/`Error`), but **no save-error UI is surfaced yet** — see §12.3.

### 11.6 Performance intent

Targets from the technical strategy:

- Preview parameter response under 100 ms, 200 ms floor.
- Scrub response under 150 ms, 300 ms floor.
- Preview playback at 30 fps target, 24 fps floor for 1080p plus LUT and grain.
- Export at least real time, with 2× real time as a target for 1080p24.

These are targets, not universal marketing claims. Pixel 8 testing recorded 26 fps with zero dropped frames in one measured 1080p30 LUT/grain/canvas scenario. Mid-range validation is still missing.

**Delivered in the 2026-08-13 optimization tranche:**

- Steady-frame GL allocation reduction: retained LUT/tint arrays, retained uniform-cache storage, cached attribute locations and buffers, identity-cached packed grade uniforms.
- Scrub coordination: immediate visual playhead, 30 Hz decoder mailbox, closest-sync seeks during drag, one exact seek on completion.
- Timeline reorder committing once on release rather than per boundary crossing.
- Actor-based persistence replacing editor-owned cancel/relaunch debounce jobs.
- Immediate project rebuilds cancelling superseded delayed film-effect radius rebuilds.
- **Preview sources downscaled to a 1080 short side** before LUT/grade/grain processing; export remains full resolution.

**Deliberately not yet done:** optical-graph fusion and preview/export color-space parity are held pending physical-device parity gates. Hot/cold editor state partitioning, slider edit transactions, timeline virtualization, retained paused-frame redraw, and physical-device allocation validation remain open.

The 1080 preview clamp is an honest engineering detail worth stating in “honest engineering” content — it is also a reason preview and export are not pixel-identical by construction, which reinforces the §12.3 parity stop-claim.

---

## 12. Quality and evidence

### 12.1 Non-negotiable quality promise

The preview should represent the exported result closely enough for a user to grade with confidence. Color parity, deterministic grain, and export transparency are central product requirements.

### 12.2 Current evidence

- Android v1 functionality has been exercised on Pixel 8.
- Golden-frame tests pass on available real hardware within the current tolerance.
- Shared preview/export effect construction reduces drift risk.
- Unit and instrumented tests cover timeline operations, LUT parsing, look updates, render behavior, and export policies.
- Preview performance has been measured using ExoPlayer decoder counters rather than Compose frame timing.
- Unit coverage was added for the persistence actor’s concurrency and latest-revision folding, scrub-seek conflation, single-commit reorder, the preview 1080 downscale, the grade uniform cache, and the built-in preset catalog’s size and id uniqueness.

### 12.3 Known gaps and stop-claim areas

1. **Preview/export color parity:** a dedicated test identified measurable divergence in at least one path and remains a central release concern. Do not claim certified preview/export matching until fixed and gated.
2. **HLG/10-bit export:** imports/probes but export has failed on currently tested devices. Do not market HDR/HLG export support.
3. **Device matrix:** only Pixel 8 and an emulator are documented; Snapdragon and representative mid-range hardware remain untested.
4. **Input corpus:** VFR, 4K60, no-audio, and additional rotation cases need broader fixtures.
5. **Production signing:** current release artifact uses a debug key and is not store-shippable. The build is still at `versionCode 1` / `versionName 0.1.0`.
6. **Billing verification:** client-side gating exists; server-side purchase verification and full lifecycle validation remain incomplete.
7. **Legal/store readiness:** privacy, terms, Data Safety, product configuration, and support requirements remain.
8. **Free-tier preset gating:** built-in preset shelves bypass the three-LUT free limit (§10.3). A packaging decision is required before any Free/Pro matrix is published.
9. **Save-error surfacing:** the persistence actor tracks and retries write failures, but nothing tells the user when a save ultimately fails. Durable fsync/atomic-replace fault injection is also untested.
10. **Preview resolution clamp:** preview processes at a 1080 short side while export is full resolution, which is a structural contributor to preview/export divergence and must be accounted for in the parity gate.
11. **Welcome video:** the motion welcome path is implemented but pinned off in favor of a static image; a decision is needed before launch assets are produced.

### 12.4 Claim matrix

| Claim | Status | Approved wording |
|---|---|---|
| On-device media editing | Available | “Your footage is processed on device.” |
| No cloud media upload required | Available | “Finish without uploading your footage.” |
| Android support | Available/Beta until store release | “Built for Android.” |
| iOS support | Planned | “iOS is planned.” |
| Custom `.cube` LUT import | Available, Pro | “Import your own 3D `.cube` LUTs.” |
| Log workflow categories | Available | “Organize LUTs for MotionCam, DJI, Fujifilm, Apple Log, standard, and other log workflows.” |
| Automatic exact camera-profile detection | Not supported | Do not claim |
| Live preview | Available | “See look changes while you work.” |
| Preview exactly matches export | Not currently approved | Do not claim until parity gate passes |
| HDR/HLG export | Not approved | Do not claim |
| 4K export | Available for Pro where supported | Always include “where supported” |
| H.265 export | Available for Pro where supported | Always include “where supported” |
| Grain-preserving export | Design intent with policy | “Grain-aware bitrate settings help preserve texture.” |
| 25 built-in presets | Available | “25 built-in presets across Base and Filmic collections.” |
| Preset lineage / Modified state | In progress (uncommitted) | Do not claim until shipped |
| Consolidated Look tab | In progress (uncommitted) | Do not show in store assets until shipped |
| Batch Auto Base on import | Available | “Level a whole import in one step.” |
| Automatic rotation from source | Available | “Upright footage stays upright on import.” |
| Filmic presets reproduce named film stocks | Not supported | Do not claim |
| Preview renders at full export resolution | Inaccurate | Preview processes at a 1080 short side; export is full resolution |
| Motion welcome reel | Not current | Static welcome image ships today |
| Fully offline app | Inaccurate | Use “on-device media processing”; RevenueCat requires network |
| No watermark | Packaging commitment | Verify release behavior before store publication |
| Color accurate | Aspirational/qualified | Prefer “color-conscious” until parity validation closes |

---

## 13. Platform and release strategy

### 13.1 Phase 1: Android

Android is the launch platform. The current technical baseline targets API 29+.

Launch priorities:

1. Fix and gate preview/export color parity.
2. Resolve or explicitly exclude HDR/HLG export.
3. Complete physical-device coverage, especially Snapdragon and mid-range.
4. Configure production signing and CI release gates.
5. Complete legal/privacy/store materials.
6. Validate RevenueCat products, restoration, renewal, cancellation, refund, reinstall, and offline entitlement behavior.
7. Run a private beta with 30–100 target shooters before broad paid acquisition.

### 13.2 Phase 2: iOS

iOS is planned after Android stability. It requires a dedicated AVFoundation/Metal rendering path and cross-platform color comparison. Pricing and willingness to pay must be revalidated on iOS rather than assumed.

### 13.3 Desktop

Desktop is a separate future initiative, not part of v1. Do not let desktop work delay a trustworthy Android launch.

---

## 14. Roadmap

### 14.1 Release-critical

- Preview/export color parity fix and automated ship gate.
- Real-device compatibility matrix completion.
- HLG policy decision.
- Production signing and store pipeline.
- Privacy, terms, Data Safety, support, and billing lifecycle completion.

### 14.2 High-value next initiatives

These deepen the finishing niche:

1. LUT folders and stronger metadata/profile matching.
2. ~~Saved custom looks~~ *(delivered: custom presets with lineage)* — delivery presets refinement remains.
3. Video scopes: waveform, vectorscope, histogram.
4. Better before/after comparison.
5. Higher-quality grain options and grain plates.
6. Halation and diffusion quality refinement.
7. Batch apply *(partly delivered: per-panel apply-to-all and batch Auto Base on import)* and batch export.
8. Broader HDR/log input handling.
9. iOS parity.
10. Save-failure surfacing and durable-write fault coverage.

### 14.3 Later expansion

Only pursue after the finishing workflow is trusted and retained:

- Titles and captions.
- Transitions.
- Multitrack compositing.
- Speed tools.
- Masks and keyframes.
- Cloud sync.
- Collaboration.
- Template or asset marketplaces.

### 14.4 Explicit non-goals for current v1

- RAW decoding.
- Camera capture.
- Multi-track/PIP.
- Text, stickers, or captions.
- Speed ramps or frame interpolation.
- Advanced audio editing.
- Cloud accounts or collaboration.
- Desktop and iOS in the Android v1 release.

Any proposed feature must answer: **Does this materially help log or standard footage become a better graded deliverable?** If not, it should not displace finishing reliability.

---

## 15. Marketing strategy

### 15.1 Launch narrative

**Act 1: Capture has changed.** Phones and specialist camera apps can produce footage worth finishing seriously.

**Act 2: The workflow is broken.** Creators either accept a shallow filter, fight a general editor, or wait for a desktop round trip.

**Act 3: Filmshift closes the gap.** A focused, on-device finishing studio built around motion, log-aware LUTs, color, grain, and delivery.

### 15.2 Content pillars

1. **From log to finished:** workflow education for MotionCam, DJI, Fujifilm, Apple Log, and standard footage.
2. **Why motion matters:** temporal grain, playback preview, export compression, and why video finishing differs from still presets.
3. **The anatomy of a filmic image:** rolloff, split tone, diffusion, bloom, halation, and grain.
4. **Mobile craft:** serious results without the desktop round trip.
5. **Honest engineering:** device limits, codec choices, privacy, and quality testing.
6. **Creator outcomes:** before/after stories and finished work.

### 15.3 Launch asset checklist

- Primary logo package and usage sheet.
- App icon exports.
- Store screenshots organized around the end-to-end workflow.
- Short before/after motion reel.
- LUT category demonstration.
- Preset collection showcase (Base versus Filmic on the same shot).
- Welcome screen and project-library filmstrip captures.
- Grain and halation close-up comparison.
- Export-quality explainer.
- Privacy graphic explaining on-device footage processing and purchase-only networking.
- Feature matrix for Free and Pro.
- Compatibility and known-limitations page.
- Press kit with boilerplate, screenshots, founder story, and approved claims.

### 15.4 Store-listing structure

1. Outcome-led headline.
2. Before/after proof.
3. Log and standard LUT workflows.
4. Fine control over light, color, grain, and effects.
5. Focused timeline and canvas.
6. On-device media processing.
7. Export options, qualified by device support.
8. Transparent Free/Pro value.

### 15.5 Partnership opportunities

- Mobile cinematographers and educators.
- MotionCam creator community.
- DJI and Fujifilm workflow educators.
- iPhone/Apple Log filmmaking educators, while remaining clear that Android is the current app platform and Apple Log footage is imported media.
- Independent LUT and look creators under transparent licensing/revenue-sharing terms.

Do not imply official device-brand endorsement without a written partnership.

---

## 16. Metrics and decision framework

### 16.1 North-star outcome

**Successful finished exports per activated creator.**

This measures whether Filmshift completes its core job rather than merely attracting installs or panel interactions.

### 16.2 Activation funnel

Track:

1. Install/open.
2. Project created.
3. First media import.
4. First visible look change.
5. First successful preview playback.
6. First completed export.
7. Second project or repeat export.

### 16.3 Product quality metrics

- Import success by codec, transfer, resolution, device, and source app.
- Preview frame rate and dropped frames.
- Scrub and slider response latency.
- Export success rate and failure reason.
- Requested versus delivered resolution/bitrate.
- Preview/export pixel or perceptual delta.
- Crash-free sessions.
- Support contacts by device and media type.

### 16.4 Business metrics

- Free-to-Pro conversion.
- Paywall view to purchase.
- Plan mix.
- Monthly renewal.
- Annual refund/cancellation timing.
- 90/180-day contribution LTV per install.
- Refund and chargeback rate.
- Support cost by paid cohort.
- LTV:CAC, with at least 2× as a conservative floor and 3× preferred before scaling acquisition.

### 16.5 Research questions

- Which capture ecosystems create the strongest retention: MotionCam, DJI, Fujifilm, Apple Log, or standard footage?
- Are users buying for LUT workflow, grain, color controls, optical effects, or export trust?
- Where do users abandon the first export?
- Does a trial outperform the existing Free demonstration without increasing cancellation distrust?
- Which device failures create the most support cost?

---

## 17. Governance for future initiatives

Every marketing campaign, brand collaboration, product expansion, or pricing experiment must document:

1. Target audience.
2. User problem and intended outcome.
3. Relationship to the finishing strategy.
4. Current maturity label.
5. Evidence supporting every public claim.
6. Privacy and entitlement impact.
7. Device/platform scope.
8. Success metric and review date.

### 17.1 Feature acceptance test

A feature belongs in the core roadmap when it:

- Improves image quality, workflow speed, confidence, or delivery reliability.
- Works in motion, not only on a still frame.
- Preserves non-destructive editing.
- Can be previewed honestly.
- Can be exported consistently.
- Has a supportable device story.

### 17.2 Brand acceptance test

An initiative is on-brand when it feels:

- Focused rather than broad.
- Expert but understandable.
- Premium but not ostentatious.
- Film-inspired without making false physical-emulation claims.
- Honest about limitations.
- Designed around finished moving images.

---

## 18. Open decisions

> Portrait LUT expansion is specified in
> [`docs/portrait-lut-expansion-plan.md`](docs/portrait-lut-expansion-plan.md).

The following require explicit product decisions and updates to this document:

1. Final Play Store launch date and beta period.
2. Whether HLG is fixed, labeled beta, or excluded from v1.
3. Final verified preview/export parity threshold.
4. Final store SKUs and regional prices.
5. Whether Founding Lifetime launches and when it ends.
6. Final free-tier control gating beyond projects, LUT count/import, resolution, and codec — including whether the Base and Filmic preset shelves are gated, or the free tier is restated in preset terms (§10.3).
7. Support SLA and public compatibility policy.
8. Scope and timing of iOS.
9. Whether third-party LUT packs become a marketplace, subscription benefit, or one-time add-on.
10. Whether Filmshift will make any calibrated-monitor or professional color certification claim in the future.
11. Whether the welcome screen ships with a looping video or the static image (the video path is currently pinned off).
12. Whether the consolidated **Look** tab lands for v1, and whether the preset browser gains its own rendered preset thumbnails rather than reusing LUT thumbnails.

---

## 19. Glossary

| Term | Definition |
|---|---|
| **Film simulation** | A digital finishing approach inspired by characteristics associated with film, including tone, color response, grain, halation, bloom, and diffusion |
| **LUT** | Look-Up Table that maps input color values to output values |
| **3D `.cube` LUT** | A common text format representing RGB color transforms |
| **Creative LUT** | A LUT intended mainly to create a style, usually after footage is in its expected display or working space |
| **Conversion LUT** | A LUT intended to transform a specific log encoding into a display-referred space such as Rec.709 |
| **Log** | A transfer curve that preserves highlight/shadow information but appears flat before conversion or grading |
| **Rec.709** | Standard HD video color/transfer convention used here as shorthand for standard display-referred footage |
| **Grain** | Procedural moving texture used to create film-like image structure |
| **Halation** | Warm edge glow around bright areas, inspired by light scattering in film layers |
| **Bloom** | Soft glow spreading from bright image regions |
| **Diffusion** | Whole-image softening, highlight glow, and/or black lift inspired by optical diffusion filters |
| **Rolloff** | The way highlights transition toward clipping |
| **On-device** | Processing performed locally on the user’s device rather than by a Filmshift media-processing server |
| **Non-destructive** | An edit stored as adjustable metadata without permanently changing the source file |
| **Golden frame** | Reference image used to detect rendering/color regressions |
| **ΔE** | A perceptual color-difference measure |

---

## 20. Canonical summary

Filmshift is an Android-first, private, on-device mobile video-finishing studio for creators working with log or standard footage. Its purpose is to turn mobile capture into a polished, filmic deliverable through a focused workflow: arrange and trim clips, start from one of 25 built-in presets or import a LUT, refine light and color, add procedural grain and optical effects, compare the result in motion, and export transparently.

The brand is cinematic, precise, modern, premium, minimal, and technically credible. The primary message is **“Film simulation built for motion.”** Filmshift must never position itself as a full general editor or promise unverified color/HDR behavior. Its business model should let free users complete a real clean export and charge for specialist depth, advanced LUT workflows, project capacity, and higher delivery options.

The near-term mission is not feature sprawl. It is trust: preview/export parity, device compatibility, honest export quality, clear privacy, and a production-ready Android launch. Once that foundation is proven, Filmshift should deepen the finishing niche through scopes, LUT organization, presets, grain options, batch workflows, robust log/HDR handling, and eventually iOS parity.
