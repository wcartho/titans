# Titans — 3D asset spec (what the engine loads)

Format: **glTF 2.0 binary (.glb)**, one file per asset, placed under `src/main/resources/assets/titans/models/`.
Textures embedded in the GLB (PNG preferred; JPEG ok for base colour). Units: metres, +Y up, model faces +Z.


## Titan (one skinned mesh, ~8 blocks = 8 m tall at scale 1)
- Single skin, max **4 joints per vertex**, weights normalised, <= 128 joints.
- Required joint names (case-sensitive; extra joints are fine and are animated if the clips key them):
  `root`, `hips`, `spine`, `chest`, `head`, `thigh_L/R`, `shin_L/R`, `foot_L/R`, `toe_L/R`,
  `upperarm_L/R`, `forearm_L/R`, `hand_L/R`, `cockpit_eye` (empty at the pilot's eye point), `muzzle_R`, `muzzle_L`,
  `thruster_L/R/back` (empties; dash flames attach here).
- Clips (names exact): `idle`, `walk_f`, `walk_b`, `strafe_L`, `strafe_R`, `sprint`, `dash_f/b/L/R`, `land`, `embark`, `disembark`,
  `fire_r_additive` (additive against first frame), `hit_additive`. Foot contact at 0% and 50% of each locomotion loop.
- Materials: metallic-roughness PBR. Textures: base colour (sRGB), metallic-roughness (G rough, B metal), normal (OpenGL +Y),
  emissive for lights/optics, occlusion (R). 2K per material set max for the body; 4K total budget per titan.
- Budget: 120k triangles for the exterior, LODs optional (`<name>_LOD1`, `_LOD2` meshes).

## Cockpit (first person interior, separate GLB)
- Origin = pilot eye point. Dials/screens as separate materials named `screen_*` (the engine renders HUD into them later).
- <= 80k triangles. Pilot arms are separate meshes skinned to `hand_*`/`forearm_*` joints.

## Weapons (one GLB each)
- Joints: `root`, `muzzle`, `eject`, `grip_R`, `grip_L`, `magazine`; clips `idle`, `fire` (additive), `reload`, `equip`.


## Bundled SFM import

The supplied BT model lives in `titan/`. Regenerate `src/main/resources/assets/titans/models/titan.glb` with
`python tools/convert_bt.py` from the project root. The converter needs NumPy, SciPy, Pillow and srctools.
It reads the Source MDL, VVD, DX90 VTX, VTF textures and DMX pose correction. It preserves the Source
bone names and 141 weighted joints for this asset. The client CPU-skins that rig and submits it to Minecraft's world
passes with embedded albedo, decals and an emissive optic. This path supports the imported rig without the proposed
128-joint GPU budget. The forward gait is generated against the corrected SFM pose. The full PBR material pass and
dedicated first-person cockpit are future work.
