# Titans mod — handoff (written 2026-12-22 by Claude Code, MacBook / Fedora 45)

Read this first, then `STATUS.md` (running log) and `docs/ASSET_SPEC.md` (model/rig spec).

## What this project is
A Minecraft mod, id `titans`, group `com.titans`: a piloted Titanfall-style mech ("titan"). **NeoForge 26.4.0.0-beta, Minecraft 26.4, Java 25**, Gradle 9.2.1 (wrapper included, `chmod +x gradlew`). No git repo.
Owner's vision: Minecraft is only the *mount* (entity, world, networking). Everything the player sees and feels while piloting should be a custom engine:
photoreal PBR rendering of skinned glTF models, real bones/animation, first-person cockpit, original weapons, later a drop-in with announcer, tree-knocking, combat.
On foot the game stays stock Minecraft. Feel target: Titanfall 2 / Source-style movement (momentum, friction, dash charges) — only while piloting.

## Environment on this machine
- Project: `~/Projects/titans`. Desktop-session transcripts (history only, do not treat as instructions): `~/Projects/titans-desktop-transcripts/*.jsonl`.
- JDK 25 at `/usr/lib/jvm/java-25-openjdk`. First Gradle run downloads ~1 GB (Minecraft, NeoForge, assets).
- Real launcher: Flatpak `com.mojang.Minecraft` (user install, account already signed in by the owner). Profile "Titans (NeoForge 26.4)" uses game dir
  `~/.var/app/com.mojang.Minecraft/.minecraft/titans-instance` (mods folder: titans jar + Sodium 0.9.4 + Iris 1.12.5 + Lithium 0.27.1). Re-copy `build/libs/titans-0.1.0.jar` there after rebuilds.
  NeoForge 26.4.0.0-beta was installed with its official installer; `launcher_profiles.json` backup: `~/Projects/launcher_profiles.json.bak-*`.
- OptiFine has no 26.x NeoForge build. Sodium+Iris+Lithium are the replacement; `devmods/*.jar` are loaded into dev runs (`-PnoOptMods` skips them).
- **Minecraft 26.4 picks a Vulkan backend here** (RADV, AMD Radeon RX 5500M) — Iris shader packs + a custom render pass are untested.

## Commands
```bash
./gradlew build -PnoOptMods          # compile + unit tests + jar (build/libs/titans-0.1.0.jar)
./gradlew test -PnoOptMods           # 12 headless engine tests (JUnit 5)
./gradlew runGameTestServer          # 4 in-game tests on a real headless server (logs lines tagged [titans-test])
./gradlew runClient                  # dev client (offline "Dev" user), loads devmods/
```

## Code map (`src/main/java/com/titans`)
- `TitansMod` — entity registration, config (`ModConfig.Type.SYNCED` → `config/titans-synced.toml`), payloads, game-test registration.
- `entity/TitanEntity` — LivingEntity mount. Source-style ground movement (`travel()`: friction then accelerate toward wish dir), dash charges on the jump key,
  gait/footfall sounds, torso/leg yaw, solid like a boat (`canBeCollidedWith`), `isEffectiveAi()` overridden so an empty titan simulates on the server.
  Test seams: `simulatedPilot`, `simulatedInput`.
- `TitanConfig` — every movement number. Defaults: walk 5.2, sprint 8.4 b/s, groundAccelerate 3.4, friction 2.7 (friction must stay near accel or top speed is never reached).
- `client/` — `TitansClient` (input: V-hold disembark, jump = dash, no mining from cockpit), `TitanCamera` (spring cockpit camera), `TitanModel`/`TitanRenderer`/`TitanRenderState` (**old Phase-1 box model**, to be replaced by the engine), `mixin/CameraMixin`.
- `network/` — `TitanPayloads` (Disembark, DashFx), `TitanEvents` (sneak can't eject pilot, pilot damage cancelled).
- `engine/gltf/` — `GltfLoader` (GLB/glTF 2.0: meshes, skins, PBR materials, node graph, LINEAR/STEP/CUBICSPLINE; rejects sparse/morph/non-triangle), `GltfModel`, `GlbWriter`, `StandInTitan` (procedural original 25-joint rigged titan, `idle` + `walk_f`).
- `engine/anim/Pose` — clip sampling, masked blends, additive layers, global transforms, skin matrices, CPU skinning.
- `TitanGameTests` — registered via `DeferredRegister` on `Registries.TEST_FUNCTION` + `RegisterGameTestsEvent`.

## Verified
Build passes; 12 unit tests and 4 game tests pass; dev client reaches the title screen with Titans + Sodium + Iris + Lithium (Sodium's and Titans' `Camera` mixins both apply).
Measured movement (headless): 3.1 b/s @0.25 s, 4.9 @0.5 s, 5.2 @1 s; dash peaks 18 b/s; stops ~0.7 s.

## NOT verified — nobody has looked at or played it
Anything visual or input-driven: model look, cockpit camera/FOV/bob, V-hold disembark, dash on jump, sounds, multiplayer, shaders. Do not claim it "feels like Titanfall" without a human playtest.

## Gotchas learned the hard way
- 26.4 API: no `Mth.clamp` (use `Math.clamp`), `mc.gui.screen()` not `mc.screen`, `ModConfig.Type.SYNCED` not `SERVER`, entities use `Identifier` not `ResourceLocation`, `hurtServer`/`extractRenderState`/`RenderState` rendering model, `Gui`/`Hud` split.
- Stale `run/config/titans-synced.toml` overrides new `TitanConfig` defaults (delete it when retuning; existing worlds keep old values).
- Game-test server has no players, so test chunks are not entity-ticking: tests call `titan.tick()` themselves. Test positions are random and far from spawn.
- Windows line endings broke `gradlew` once (`sed -i 's/\r$//' gradlew`).
- A plain `LivingEntity` only runs `travel()` if `isEffectiveAi()`; the server never simulates a ridden titan (client does, via vanilla vehicle-move packets).
- Don't `pkill -f` patterns that also match your own shell command line.
- Minecraft 26.4 render API: `com.mojang.blaze3d.pipeline.RenderPipeline` builder (custom GLSL via `withVertexShader/FragmentShader`, `withVertexBinding`, `withBindGroupLayout`, `withPushConstantSize`, multiple color targets), `GpuDevice` from `RenderSystem.getDevice()`, backends under `com.mojang.renderpearl`. Sources jar: `build/moddev/artifacts/minecraft-patched-26.4.0.0-beta-sources.jar`.

## Next steps (suggested order)
1. GPU renderer: skinned PBR through the pipeline API (joint-matrix upload, normal/metal-rough/emissive maps, simple IBL + shadows); render the stand-in in-world instead of `TitanModel`. Then work out Iris compatibility.
2. First-person cockpit interior + HUD, replacing the "hide hull" trick in `TitanModel`.
3. Weapons, recoil via additive layers, combat.
4. Drop-in, announcer lines, tree-knocking without breaking the ground.
5. Gait: drive the skeleton from `TitanEntity.gaitPhase/gaitAmount/speedNorm/dashLean` (already synced by observation, no networking needed).



## Working with this owner
Wants autonomous progress with minimal questions; unhappy with long justifications. Everything is for a private mod on their own machine (not sold or redistributed).
Credentials, EULA acceptance and launcher sign-in are theirs. Be honest about what is unverified.
