# Filmshift (lean)

Android app that applies a film look (LUT), grain, bloom and halation to **one
already-edited video** and exports it. It is a finishing tool, not an editor.

Read before changing anything: `docs/01-product-spec.md` (scope), `docs/02-architecture.md`
(rules), `docs/08-lessons-learned.md` (pitfalls).

## Modules

- `:core` — pure Kotlin. No Android imports, ever.
- `:render` — GL + Media3. Shaders in `render/src/main/assets/shaders/`.
- `:app` — Compose UI, ViewModels, LUT library, export service.

## Non-negotiable rules

1. **Scope.** No timeline, trim, split, multi-clip, canvas, projects, presets, grading
   panels, subscriptions or network calls. If a request needs one, stop and ask.
2. **The effect chain is built once per opened video.** Sliders write to `LookState`
   (uniforms) only. Never call `setVideoEffects` in response to a parameter change.
3. **Preview and export share `EffectChain.build`.** No second code path.
4. **GL objects only on the GL thread.** Transformer and ExoPlayer only on Main.
5. **One player.** Created on STARTED, released on STOPPED; released before export starts.
6. **No background media work** besides preview and export.
7. **Grain seed = presentation timestamp**, never a frame counter.
8. **LUT textures are `GL_RGB16F` 3D**, sampled with the texel-center inset.
9. **Errors become user-facing states** with an actionable message. Nothing is only logged.
10. **Respect the line budget** in `docs/05-implementation-plan.md`.

## Commands

```bash
./gradlew :core:test                       # JVM unit tests
./gradlew :render:testDebugUnitTest :app:testDebugUnitTest
./gradlew :render:connectedDebugAndroidTest  # GL + media tests, device required
./gradlew :app:installDebug
scripts/lutgen.sh                          # regenerate bundled LUTs from tools/lutgen/looks.py
```

## Testing

- GL/shader changes: golden + grain-statistics tests must pass; re-record goldens only
  with a stated reason in the commit message.
- `PreviewExportParityTest` tolerance is 6 code values per channel. Never loosen it.
- Performance claims only from real devices via ExoPlayer `DecoderCounters`, never the emulator.
