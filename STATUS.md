# Titans — status (2026-12-22, MacBook / Fedora)

NeoForge 26.4.0.0-beta, Minecraft 26.4, Java 25. No git repo.

## Verified (headless)
- `./gradlew build` passes. Fixed 26.4 API breaks: `Mth.clamp` -> `Math.clamp`, `mc.screen` -> `mc.gui.screen()`,
  `ModConfig.Type.SERVER` -> `SYNCED` (config file is `config/titans-synced.toml`; a stale file overrides new defaults).
- `./gradlew runGameTestServer` runs 4 tests (spawn_settle, movement_curve, embark_rules + vanilla always_pass) — all pass.
  They tick the titan by hand (the test server has no entity-ticking chunks) and use `simulatedPilot/simulatedInput` test seams.
- Dev client (`./gradlew runClient`) reaches the title screen with Titans + Sodium 0.9.4 + Iris 1.12.5 + Lithium 0.27.1; the Titans
  and Sodium mixins into `Camera` both apply. MC 26.4 chose the Vulkan backend on this machine.

## Bugs found and fixed this session
- Empty titan never simulated (plain LivingEntity only travels when `isEffectiveAi()`); overridden.
- gradlew had CRLF line endings (Windows copy).
- Titan was not solid; now `canBeCollidedWith` -> true (pilot excluded by vanilla `canCollideWith`).
- Model feet sank 0.25 block into the ground (HIP_Y 8 -> 7).
- Ground accel/friction retuned 5.5/4.5 -> 3.4/2.7 to match the desktop plan's ~0.6 s ramp
  (measured: 3.1 b/s @0.25 s, 4.9 @0.5 s, 5.2 @1 s; dash peaks 18 b/s; stops in ~0.7 s). Friction must stay near accel or top speed is never reached.

## NOT verified (nobody has seen or played it)
- Anything visual: model look, cockpit camera, FOV, bob, hull hiding in first person, sounds.
- Input: V-hold disembark, dash on jump key, right-click embark with a real client.
- Multiplayer behaviour, shader packs (Iris + Vulkan backend), real-world feel vs Titanfall 2.

## Play it
Launcher profile "Titans (NeoForge 26.4)" -> game dir `~/.var/app/com.mojang.Minecraft/.minecraft/titans-instance`
(mods: titans, sodium, iris, lithium). Spawn a titan with `/summon titans:titan` (cheats on). Right-click to climb in, hold V to climb out.
Remove the sodium/iris/lithium jars from that mods folder if anything misbehaves.
Re-copy `build/libs/titans-0.1.0.jar` into that folder after each rebuild.

## Next (desktop plan phases 2-8)
Compile-checked Phase 1 only. Remaining: custom mesh/animation engine, titan model + textures, weapons/combat,
drop-in with original announcer lines, tree-knocking, polish.

## Engine work (2026-12-22, later)
User direction: custom engine, not Minecraft's voxel/box models; Minecraft only provides the mount entity, world and networking.
- `com.titans.engine.gltf` — glTF 2.0/GLB loader (meshes, skins, PBR materials, node graph, LINEAR/STEP/CUBICSPLINE animation);
  rejects sparse accessors, morph targets, non-triangle modes and out-of-range data with clean IOExceptions.
- `com.titans.engine.anim.Pose` — clip sampling (loop/clamp), masked blending, additive layers (recoil/hit), global transforms,
  skin matrices, CPU skinning. 8 headless unit tests in `src/test` (`./gradlew test -PnoOptMods`), all passing.
- NOT done yet: GPU renderer. Minecraft 26.4 exposes a `GpuDevice`/`RenderPipeline` API (custom GLSL, vertex formats, bind groups,
  push constants, MRT; Vulkan backend on this machine) which is the planned route for the PBR renderer. Iris shader-pack
  integration for the custom pass is unsolved.
- Models: user will supply. See docs/ASSET_SPEC.md.

## Stand-in titan (2026-12-22, evening)
- `engine/gltf/GlbWriter` + `engine/gltf/StandInTitan`: procedurally generated, original, 25-joint rigged GLB (~7 m, boxes skinned
  rigidly per bone) following docs/ASSET_SPEC.md names, with `idle` and `walk_f` clips. Placeholder only; any GLB with the same
  joint/clip names replaces it. 12 headless tests pass (`./gradlew test -PnoOptMods`): spec joints present, weights valid,
  bind pose exact, outward winding, stands on the ground, walk clip swaps legs and keeps the planted foot grounded.
- Next: GPU renderer on Minecraft's RenderPipeline API (skinned PBR), then render the stand-in in-world replacing the box model.

## Supplied SFM Titan integration

The live renderer now draws the converted BT GLB. The original cubes serve as a load-error fallback.
The supplied DMX supplies the corrected idle stance. The imported skin drives a distance-based walk,
torso aim and dash lean. Boarding hides the rider mesh inside the hull and first-person view omits the
front hatch. The converter and source layout are documented in `docs/ASSET_SPEC.md`.

Verified in the Vulkan dev client with Sodium, Iris and Lithium loaded and shader packs off. Spawned and viewed the textured Titan, boarded by right-click, walked, dashed and dismounted by holding V. The debug overlay showed 60 FPS with one Titan in the 854×480 test world. The build passed 13 unit tests and the game-test server passed all four in-game tests. The launcher profile's mod JAR matches the build.

## Idle, pilot access and cockpit display

The exterior rig now rests with a forward hunch and bent elbows. The optic pauses at the ends of its idle
sweep, and the shoulders settle slightly after the torso. The hatch raises and the arms clear the way during boarding.
The server reserves the seat and starts the access timeline. The same phase drives the rider approach, hatch,
first-person reaches, camera, sounds and HUD. Controls unlock after the latch. Exit requires a stop
and a clear landing. The new first-person overlay shows live hull and dash values and the remappable exit hold.
The dedicated interior mesh and directional locomotion clips are still pending.

## Canopy and display startup

The pilot view uses original canopy art with separate windshield and side panes, hard supports, and inset displays.
The art is generated by `tools/draw_cockpit_frame.py`. The hatch closes onto an unpowered cockpit. The server
then holds a 28-tick startup phase: the power bus comes up, the pilot link starts, and the sight aligns before
control and the live readouts come online. Startup flicker is confined to the instrument displays.

The [campaign cockpit reference](https://www.gamesradar.com/titanfall-2-pilot-helmet-collectibles-location-guide/5/)
informed the viewport framing. The [Jack and BT campaign trailer](https://www.youtube.com/watch?v=V24ONWLpVmY)
and [campaign playthrough](https://www.dailymotion.com/video/xa1y6py?start=1626) informed the boarding-to-control sequence.

### Hatch seal and forward display

Boarding now seats the camera behind a moving hatch edge. The camera compresses and rebounds at the physical latch,
and the exterior vanishes behind the shut hatch. The forward viewport is composited as four dark display surfaces.
Their feeds scan on from the center outward during the revised startup; the reticle and controls come on after alignment.
Exit reverses the visible sequence. The canopy is original artwork and the viewport reuse is a camera-space composite.

## 3D cockpit handoff

The first-person cockpit now renders as 3D geometry. The thin off-center windshield seams and the projected
instrument positions follow the supplied reference's visual roles. Interior and exterior share the same torso
pitch. See `docs/COCKPIT_HANDOFF.md` for the render path, current verification, and the weapon asset inventory.

## Cockpit refit (2026-12-22, late)
Removed the authored cabin (beams, hatch, trim, harness, metal/trim shaders). The displays now fill the BT model's own front aperture
and are anchored to its spine joint; seat moved to COCKPIT_UP 5.25 / FORWARD 0.17 so the model's interior frames the view.
Fit was derived offline from the posed GLB, not seen in game. Build, 13 unit tests and 4 game tests pass. Needs a playtest.

Second pass (same night): ran the game with the new scripted playtest and fixed what the screenshots showed. Seat raised and moved back
(UP 5.52 / FORWARD -0.15); the hatch is now painted in the first-person pass so the screens show the world; two screens sit on the hatch's
inner panels; hatch hinges moved to the panel edges. Verified in the Vulkan dev client (screenshots in run/screenshots, prefixes fp4_, h1_).

Third pass: screens are now the model's own beige panel surfaces (hatch panel, side walls, ceiling), found by atlas island and drawn live in the
first-person pass; outer armour hidden in pilot view so the sides read as windows/monitors; seat moved forward (FORWARD 0.0).
Verified with the scripted client playtest (fp10/fp11 screenshots). Side displays are wraparound crops of the forward camera, not real side cameras.

Fourth pass: cabin painted as an overlay over a clean world capture, all displays are windows with uniform screen-space scanlines, measured even
bezel around the hatch display, big opaque HUD, seat UP 5.70 / FORWARD 0.18. Verified with the scripted client playtest (fp16-fp18 screenshots).

## XO-16 chaingun (2026-12-22, night)
Built from the supplied `bt7274-rig-v01.blend` and texture archive. `tools/convert_xo16.py` reads the Blender 2.93 file directly (`tools/blendread.py`,
no Blender needed) and writes `models/xo16.glb`: the XO16 armature (72 joints), five skinned meshes, baked albedo/emissive textures, and the reload clip
(the rig's Copy Transforms constraints are evaluated for the deform bones). `tools/make_xo16_sounds.py` synthesises the sound set.
- Server (`TitanEntity.tickWeapon`, `weapon/Xo16`): hold the attack button to spin up (0.4 s) and fire 10 rounds/s from a 40-round magazine, hitscan
  from the pilot's eye with a cone that widens while moving, 6 damage per round, R reloads (3.0 s), empty trigger pull starts a reload.
  Synced: ammo, reload ticks, spin, shot counter. `ShotFx` tells clients where each round landed.
- Client: `Xo16Gun` skins and animates the model (feed wheels, bolt, reload clip); `TitanGunFx` holds the weight springs (kick, climb, drift,
  aim lag, shoulder rock, footfall bob), casings and tracers; `GunEffects` draws muzzle flash, tracers and brass.
  `TitanMeshLayer.holdGun` raises the gun, puts the right hand on the grip with two-bone IK and drops the left arm to guard. In the cockpit the
  gun and the Titan's arms are drawn in the world pass, so they appear on the displays like everything else outside.
- Cockpit: ammo block with a segmented magazine, reload sweep and spin gauge; hit marker in the reticle. Camera kicks per round.
- Verified: game test `weapon` (spin-up, rate, ammo, hits, reload) and the scripted client run (`-Pautotest=...`: fire, reload, third person).

XO-16 polish pass: the gun cants toward the left hand for reloads (left arm reaches the magazine grip, which the clip animates), carries low across
the body while running and dashing, sinks and rebounds on landings, and converges on whatever the crosshair is on. Both arms use two-bone solves with
an elbow pole; fingers curl around the grip (squeezing with recoil) and relax on the left. The bolt stays back when empty, the ammo belt is placed from
the saved Spline IK result and follows the magazine, the muzzle flash lights the gun, reload beats kick the camera, and impacts throw block debris
and tick sounds. `-Pautotest=...x...` now also films from an external camera (an invisible armor stand) for reviewing the pose.

Reload rewrite: the blend's reload clip drives the magazine through BT-hand constraint switches that cannot be evaluated here, so the magazine
flew off and teleported back. The reload is now authored in `Xo16Gun` (release, pull, drop, fresh magazine carried up from the pickup, seat,
charging-handle pull and snap, return) and the left hand, fingers, gun cant and shoulder lean follow it. The frame around the hatch display is
drawn through the display pipeline from a copy of the anchor shrunk toward the eye (always nearer than what it frames, and in the same batch so draw
order cannot hide it). Tracers are thin fading streaks. `-Pautotest=<label>`: `insp` (gun close-ups, two reloads), `move` (run/dash, first person),
`movemext` (run, third-person front), `x` (external camera shots).

## Exterior animation rebuild
The earlier "gait audit" entry here was wrong: it passed a walk that squatted, folded the knees inward and never bent the real knee joint.
- `client/TitanRig` poses the whole skeleton (no Minecraft classes). Legs are solved per foot: thigh, shin and metatarsal, stance from the
  authored BT pose in the .blend. The `walk_f` clip in titan.glb is no longer used by the game.
- `TitanEntity.updateGait` supplies travel direction, hip turn, stride, air time and landing crouch; turning in place takes steps.
- From outside the gun is carried in both hands. `Input.external` = 0 keeps the pilot's cabin pose as it was.
- Muzzle flash, burst and tracers use painted sprites (`tools/make_flash_textures.py`) and an unlit pipeline.
- Piloting ignores vanilla FOV modifiers (creative flight used to zoom the cabin out by 10%).
- Preview without the game: `src/test/.../client/RigPreview`. In game: `-Pautotest=freerig<n>`.
- `TitanRigTest`: planted feet do not slide, knees never fold inward or backward, hands stay on the gun.
- Limits: the left arm is too short for the foregrip, so that hand rests at the rear of the magazine. Feet pass close together in a strafe.

## Cockpit arms, arsenal and life of a Titan (2026-12-23)
- Arms from the seat: exact arm solve, hands fitted to the gun's surface, reload choreography in `Xo16Rig`
  (unlatch, rip, toss, fetch, align, shove, slap, rack). Client clocks run on frame time, steered by the server.
- **The XO-16 model had been drawn inside out**: its triangles were wound the wrong way, so the far walls' insides were
  what you saw and the lettering was mirrored. Fixed in `tools/convert_xo16.py` and `xo16.glb`.
- Sword and shoulder missiles from the .blend (`SwordMove`, `TitanSword`, `TitanRocket`), Vortex Shield, Electric Smoke and
  Burst Core (`TitanKit`; the core charge is saved with the Titan).
- `TitanLife`: visible damage stages, doomed state, ejection, reactor explosion, Titanfall by beacon item, stomping,
  felling trees (`TitanFallingTree`), follow/guard, fighting on its own, kneeling when left alone, five idle acts.
- A player becomes the Titan's pilot on sitting down (it used to need a clean exit, so a teleported pilot was never followed).
- Drawing (`Skinner`): parallel skinning, back faces dropped (not while a shader pack is on), glow pass limited to triangles
  that glow, vertices written straight into the buffer (needs `META-INF/accesstransformer.cfg`; falls back to the normal path
  for other vertex formats). 2160x1350, uncapped: outside view 52 -> 74 fps, cockpit 79 fps.

Keys: left mouse fire, right mouse Vortex, R reload, G missiles, C sword, X smoke, B core, jump dash, hold V exit,
Sneak+V eject. On foot: iron ingot/block repairs, sneak + right-click toggles follow/guard, `titans:titan_beacon` calls one down.
Config: `config/titans-synced.toml`, section `weapons`.

Tests: 18 unit tests, 11 game tests. `-Pautotest=<label>` labels: `free*` gaits (add `tree`), `fpseat*` seat, `fparsenal*`/`fparsenalx*`,
`fplife*`, `fpdoom*`, `fpvkit*`/`fpxvkit*`, `burstfp*`/`burstfpx*`, `fpalone*`; add `perf` for uncapped (it leaves vsync off in run/options.txt),
`-Pjfr=1` for a profile. A label starting with `tp` films third person.

## Feedback pass (2026-12-23, later)
- **Trees / stomping with a real pilot**: a pilot's client moves the Titan by packets before the server ticks, so `getX() - xo` was always 0 on
  the server (no footfalls, no trampling, no felling). `TitanEntity.measureTravel()` now measures real travel; `TitanLife` also reads the
  pilot's held keys to push through trunks. Test: `piloted_trees`. Only naturally grown leaves count as a tree.
- **Camera / chassis shake**: footfall camera impulses cut to about a fifth; hip sway reaching the cockpit cut to a tenth (it moved the
  hull frame 10 cm per step).
- **Sword**: gun-mode cut (C) is now 0.37 s to the edge crossing instead of 0.78 s, flat right to left. **Sword mode**: key 2 draws and keeps
  the blade out (gun hangs at the left hip), left click cuts (buffered, hold to chain), right button blocks (blow from the front cut to 12 %),
  key 1 sheathes. `SwordMove` HEAVY keys: pull back, a ~0.1 s cut, a held beat where it lands, slow return; torso coils and whips (`heavyTwist`),
  camera kick, 1.3x damage and knockback. Test: `blade`. Harness: `-Pautotest=fpsworn1` / `fpsworn1x`.
- **Sword mode, second pass**: held in **two hands** (fits from RigPreview `-Donly=twohand`: right under the guard, left at the pommel, fists
  around the handle), blade in front of the chest, two guards it settles into in turn, block with the broad face to the enemy. Cuts rotate
  through four kinds (right-to-left down, left-to-right rising, right-to-left flat, left-to-right down); `strokeCount` is synced.
  The gun is slung out of sight in sword mode. **No shooting while sprinting** (client does not send the trigger; server checks the
  pilot's sprint+forward input).
- **Sword mode, third pass (all tuned offline, no game boot)**: the hands are choked up under the blade root (hilt is 1.5 m long, blade root
  at y 0.7), fists rolled about the handle so the wrists stay easy. `RigPreview` modes: `armreach`, `bladecheck` (blade drift, hand-off-hilt,
  wrist bend, forearm twist, fastest joint, for guard, block and all four cuts, cockpit and outside), `rollscan`, `neutralscan`, `tunecut`
  (hill-climbs the cut tables in `SwordMove.TABLES` against wrist bend, hand-off-hilt, edge-leads and twist), `-Donly=twohand` (grip fit).
  The guard uses edges to the front so the forearms run straight at the handle; the block keeps the same grip. A unit test proves idle,
  cut and the next idle are one continuous pose.
- **26.4.1**: builds and passes against NeoForge 26.4.1.5-beta (`HudLayer` events and `DependentDeferredRegister` renamed).
- **XO-16 belt**: the rounds ride a path (drum -> sprocket -> receiver) and each shot advances them one round; only the two sprocket discs
  turn (`tools/convert_xo16.py` moves them onto `def_c_base`). The feed arm used to be spun like a wheel.
- **Ejection**: Sneak + hold V. A pilot who had been flying in creative is taken out of flight first. Hint shown on taking control and in the HUD.
- **Memory**: harness runs capped (`-Xmx2g`, direct memory 1g, screenshots throttled); daemon 2g.

Not checked: sounds by ear, real multiplayer, shader packs switched on, the installed jar inside the actual launcher.

## Sword pass 4 (hand swap, block face-out, parry, destruction)
- The hand on top of the grip follows the cut: left on top for left-to-right cuts, right on top for right-to-left; the hands pass each other during the return (`SwordMove.swap`, `TitanRig.hiltHandAt(swap)`).
- Elbows hang low in sword mode (`TitanRig.droop`, `titans.drop`), cut tables re-tuned offline (`RigPreview tunecut`), forearm twist peak 180 -> about 108 degrees, no elbow flips.
- Block: broad face to the enemy (`SwordMove.BLOCKP`, tuned with `RigPreview tuneblock`); a blow on it knocks the blade and rings out (`PARRY_AT`/`PARRY_SIDE`, `SwordMove.kicked`, camera kick).
- World damage (`entity/Wreckage`): the sword cuts soft blocks (hardness <= 3.5) in its arc and fells trees; XO-16 rounds crack soft blocks (<= 2.5) and break them. Config `swordBreaksBlocks`, `gunBreaksBlocks`; needs mobGriefing; respects spawn protection.
- Not yet looked at in the real game.

## Sword pass 5 (wide slash, sword-like idle, block turn reversed)
- Cuts are one big arc: wind-up with the blade high over the shoulder, diagonal slash across the body, follow-through; torso twist 72/84 degrees outside; in the cockpit the hands start far off to the right and finish far off to the left, off screen. Timing B_SWING .16, B_STRIKE .24 (server tick 5), B_SWUNG .32.
- Idle: blade points on ahead and up at the enemy, edge down, no longer standing up in front of the belly (`SwordMove.STANCEP`, tuned with `tunestance`).
- Block: the turn into it is reversed (negative roll) and the face still meets the blow.
- Offline tuning is now parallel: `/tmp/.../par.sh` runs one `tunecut` per table and seed (`-Dtable -Dseed`).
- Fixed a class-init ordering bug (twist constants were read as 0 while the tables were built).

## Sword pass 6 (real cutting edge, cockpit swing, destruction)
- The model's cutting edge is its straight thin side (-Z in sword space); the serrated back is +Z. Everything before this led with the back. In sword mode the sword is now turned half a turn about its length (`SwordMove.at`, `e`), with the grip rolls turned back (`TitanRig.hiltHandAt(swap, flip)`), and all cuts were re-tuned with a continuous edge-leads cost (`RigPreview edgecheck`: worst cos 0.89 or better).
- Cockpit cuts are their own tables (TABLES[1], [3]): the hands start well off right and finish well off left, the blade stays raised through the pass so its broad face sweeps across the view.
- Missiles and reactor explosions break blocks by default (`missilesBreakBlocks` now true). Titanfall blasts a ring crater and clears soft blocks (`Wreckage.slam`); footsteps crush plants (`Wreckage.crush`); config `titanfallBreaksBlocks`.
- `spawn_settle` flakes about one run in four (titan health 490-494 of 500, most likely an explosion from a neighbouring test structure); it prints the last damage source now.

## Sword pass 7 (rebuilt: screen-space cockpit cut, side rest, HUD in the corners)
- HUD: the instruments are a screen overlay in the corners (`TitanScreenHud`, hull/heading/dash on top, weapons bottom right, other systems bottom left); the cabin hologram and the exit/eject reminders are gone (the reactor-critical eject prompt stays).
- The model is drawn with its Z mirrored: the straight thin cutting edge is on +Z of the sword and the serrated back on -Z. All keys give the direction the edge must face as +Z (`RigPreview meshside` shows it; the earlier "half turn" fix was wrong and is removed).
- A cut starts from, and ends on, the side the sword was last on (`SwordMove.REST*`, `RESTP`), not the middle; after 1.1 s idle (or a block) it drifts back to the guard (`TitanGunFx.sideRest`, `startRest`).
- The cockpit cut is tuned against what the pilot's screen shows (`RigPreview cutCost`, `screencheck`): off screen on one side, across with the tip ahead, off screen on the other side. The torso twist no longer shifts the cockpit yaw (it does not turn there).
- Tuning is parallel and memory-capped: `par.sh` runs one tuner per table and seed with -Xmx700m; keep to six at a time.

## 0.2.0 (finishing pass)
- Sounds: six new synthesised sounds (`tools/gen_sounds.py`): sword block, Titanfall impact, Titan footstep, radio chirp, repair, battery; levels of all sounds checked (no clipping, means -8..-18 dB).
- Destruction: structures (villages etc.) and beds/doors/etc. (`titans:titan_proof` tag) are protected; verified in game: a plain wooden hut in the sword's arc is cut down, the village next to it is untouched (342 -> 315 blocks, the 27 lost are the hut).
- Progression: Titan Battery, Titan Plating, XO-16 Drum (recipes, icons from `tools/gen_items.py`), 12 advancements (impossible-criterion, awarded from code: `TitanAdvancements.grant`), `rebuildSeconds` wait after losing a Titan (`READY_AT` attachment), `requireAmmo` drums option.
- Behaviour: Z cycles an empty Titan's orders follow / hold / hunt (`TitanLife.Order`).
- Cockpit: BT radio lines with a chirp (`TitanPayloads.Radio`, `TitanScreenHud.radio`), a structure schematic that goes amber/red with the damage.
- Checked: dedicated server starts with the mod ("Done"), a client with Sodium + Iris + Lithium runs the whole sword scene. Not checked: a second real player, an actual shader pack (none installed; needs a download), listening to the sounds.
- Tests: 15 game tests; `TitanEntity.pin(...)` pins config values in tests (the config is not loaded there); the test mock player always reports `isCreative()`, so the code uses `hasInfiniteMaterials()`.
