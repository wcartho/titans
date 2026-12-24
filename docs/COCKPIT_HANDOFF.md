# Titans cockpit handoff

Project checkout is `~/Projects/titans`. This is the Minecraft 26.4 / NeoForge mod with the supplied BT exterior rig. The cockpit now uses the BT model's own cabin, hatch and viewport frame. The mod adds only pilot-only displays: four feed panels, scanlines and the projected HUD, fitted to the model's front aperture.

## Design and controls

- The reference is a screenshot of a Titanfall pilot riding an enemy Titan (not included in this repository). The forward image is wide and continuous in normal operation. The visible seams are thin, dark, and off-center. They slope inward lower in the view, with mounts along the frame. The split between the two center displays is visible while their signals are acquiring.
- Hull integrity is projected high in the center of the forward display. Heading is high left, the exit prompt is low left, and dash charges are low right of center. The lower right remains available for weapon information. The physical dash carries controls and trim from the supplied cockpit albedo.
- Right-click boards the Titan. The physical hatch swings on its hinge. Four display panels then acquire the outside image from the center outward. Space dashes once the system is ready. Stop and hold V for a safe exit.
- Aim pitch is shared with the exterior torso. The local camera sees the cabin from that pose with seat recoil and relative look travel. Footfalls and dash still use spring impulses. Client velocity changes drive longitudinal and lateral mount response, including braking. The cable bends respond to the same motion.

## Implementation

- No hard cockpit geometry is authored in code. The pilot sits at `TitanEntity.COCKPIT_UP/FORWARD` (eye at model (0, 6.48, 0.18)) inside the model's own cabin.
- In pilot view the world pass draws no Titan geometry at all, so the outside capture is the clean world. `TitanMeshLayer` hands `TitanCockpit` a painter that draws the cabin (consoles, cables) in the first-person pass as an overlay that moves with the model. The hatch frame and the outer armour are not drawn.
- The displays are the model's beige repeated-pattern surfaces. `TitanMeshLayer.ISLANDS` lists the four atlas islands as UV rectangles. A cockpit-material triangle whose UV centre lies inside one (minus a 0.004 ring) is a display. They are painted with `cockpit_feed.fsh`, each as a window onto the same camera image, so the hatch panel and the side walls form one continuous view. Scanlines and grain run in screen space, so the pattern is uniform across all of them.
- The frame is `TitanCockpit.drawBezel`: a thin even-width solid black strip, drawn on top (depth-test off) along `PANEL_OUTLINE`, the hatch panel outline measured from the GLB, plus one line across at `HATCH_SEAM_Y` where the upper and lower hatch meet (found from the joint weights). It is anchored to `def_c_spineB`. Loose cabin pieces around the window are culled in `TitanMeshLayer.Part.cullRim` (`RIM_*`), so only the frame and the real consoles and cables remain.
- Dev switches for `runClient`: `-Pnobezel=1` hides the frame, `-Phide=cabin` or `-Phide=screens` hides that layer. They exist to bisect stray shapes.
- A warm desert-dust wash (`FILTER_COLOR` in `TitanCockpit`, a translucent full-view quad drawn last) tints everything the pilot sees: displays, cabin, frame and HUD.
- The HUD is a plane in front of the displays (`HUD_Y/HUD_Z`) in real metres, with large opaque text and bars: hull, heading, dash charges, exit hold.
- The hatch opens about hinges (`UPPER_HINGE`, `LOWER_HINGE`, `UPPER_OPEN`, `LOWER_OPEN` in `TitanMeshLayer`).
- `TitansAutotest` is a dev-only scripted playtest: `./gradlew runClient -Pautotest=<label>` joins the test world, summons and boards a Titan and writes `run/screenshots/<label>_*.png`. A label containing `fp` boards in first person. The log line "Titan cockpit: pilot eye in model space" reports the eye position.

## XO-16

See `STATUS.md` (XO-16 section). Controls: attack button fires, R reloads. Tuning: `weapon/Xo16` (rates, damage, spread), the springs in
`TitanGunFx.update`, grip positions `low`/`high` in `TitanMeshLayer.holdGun`.

## Weapon follow-up

`~/Downloads/textures_eurq4pH.7z` lists 83 PNG textures. A matching mesh and UVs are the next asset input. The weapon can attach to the Titan's arm and grip transforms, with the muzzle and support-hand anchors authored on the prop. The lower-right HUD is the planned location for its ammunition and reload state.

## Build and verify

- `./gradlew build -PnoOptMods`
- `./gradlew runGameTestServer -PnoOptMods`
- Playtest boarding, pitch up/down, walking, dash, braking, and dismount in the Vulkan client. The packaged launcher profile is **Titans (NeoForge 26.4)**.
- Shader packs and other graphics backends remain validation items.

The 1440×900 Vulkan playtest covered entry, staggered display startup, visible cockpit movement during pitch changes, walking, dash, and exit. The test used Sodium, Iris, and Lithium with shader packs disabled. The release build passed 13 unit tests and four server game tests. The installed launcher JAR matches the build.
