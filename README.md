# Filmshift Lean — rewrite kit

Everything needed to start the lean Filmshift rewrite in a **new repository**.
Copy this whole directory out of the legacy repo; nothing here depends on the
legacy tree.

Filmshift Lean is a **finishing-touch app**, not a video editor. The user cuts,
trims and assembles their video in another editor, then opens the finished file
in Filmshift to apply a film look (LUT), grain, bloom and halation, and export.

## What's in here

| Path | What it is |
|---|---|
| `docs/01-product-spec.md` | Scope, workflow, what is in and out, product principles |
| `docs/02-architecture.md` | Modules, data flow, threading, lifecycle, stability rules |
| `docs/03-render-pipeline.md` | Shader stages, effect chain, LUT handling, grain, glow, export |
| `docs/04-ui-spec.md` | Screens, controls, ranges, states, copy |
| `docs/05-implementation-plan.md` | Milestones and tasks with acceptance criteria |
| `docs/06-testing.md` | Test strategy, which legacy tests to port, device matrix |
| `docs/07-porting-map.md` | Every legacy file worth keeping: keep / trim / rewrite / drop |
| `docs/08-lessons-learned.md` | Hard-won Media3 / GL / Android pitfalls from the legacy app |
| `docs/09-release-and-pricing.md` | One-time-payment release plan, store and privacy checklist |
| `CLAUDE.md` | Agent/contributor guidance to drop into the new repo root |
| `source/` | **Reference copies** of legacy files, at their original paths |

## About `source/`

These are verbatim copies from the legacy repo's working tree on 2026-12-08
(branch `production-readiness-c1-b2`, including uncommitted changes). They are
**reference material, not a compilable project**: many files still import
timeline, canvas, project and grade types that the lean app deletes.
`docs/07-porting-map.md` says what to do with each one.

Safe to copy almost unchanged:

- `source/core-lut/**` — `.cube` parser, LUT model, log-conversion classifier, tests
- `source/assets/luts/*.cube` — the 16 bundled looks
- `source/tools/lutgen/**` + `source/scripts/lutgen.sh` — the LUT generator
- `source/render/.../FilmshiftGlProgram.kt`, `LutTexture.kt`, `UniformCache.kt`
- `source/render/.../BitratePolicy.kt`, `MediaStorePublisher.kt`, `EncoderSupport.kt`
- `source/render/.../assets/shaders/*.glsl` (fragment shader gets trimmed)

## Decisions already made

1. Film simulation = bundled LUTs **+** user `.cube` import (including log-conversion LUTs) **+** bloom and halation. Plus grain.
2. No subscription and no paywall code. Release as a one-time purchase.
3. No desktop app.
4. New repository; this kit is its seed.
5. One video at a time. Batch export of several clips with one look is deferred.

## Starting the new repo

```bash
mkdir filmshift && cd filmshift && git init
cp -R /path/to/lean-rewrite/docs ./docs
cp /path/to/lean-rewrite/CLAUDE.md ./CLAUDE.md
cp -R /path/to/lean-rewrite/source ./legacy-reference   # optional; delete once ported
# then follow docs/05-implementation-plan.md, milestone M0
```
