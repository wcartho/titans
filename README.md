# Titans

A piloted Titanfall-style BT-7274 mech for Minecraft (NeoForge). A private, family project.

- Minecraft **26.4.1**, NeoForge **26.4.1.5-beta**, Java **25**
- Mod id `titans`, version 0.1.0

## What it does

- A 7-metre Titan you call down with the **Titan Beacon** (Titanfall from orbit: a blast crater, a shockwave, and a flattened landing zone), climb into and pilot from a first-person cabin.
- XO-16 chaingun with a belt-fed drum and reload, shoulder missiles, vortex shield, smoke, a burst core.
- Sword mode: **2** draws the two-handed blade and keeps it out, the mouse swings (alternating right-to-left and left-to-right, the sword resting on the side of its last cut), **right mouse** blocks, **1** goes back to the gun.
- Destruction: the sword and gun break soft blocks, the sword fells trees, missiles and the reactor blast terrain, footsteps crush plants. Each can be turned off in the config, and all of it follows the `mobGriefing` game rule.

## Controls (defaults, all rebindable under Controls -> Titans)

| Key | Action |
| --- | --- |
| W A S D, Shift (sprint) | walk, run (no shooting while sprinting) |
| Space | thrusters (dash) |
| Left mouse | fire the XO-16 / swing the sword |
| R | reload |
| G | missiles |
| C | sword strike (gun mode) |
| 2 / 1 | draw the sword and keep it out / back to the gun |
| Right mouse | vortex (gun mode) / block (sword mode) |
| X | smoke |
| B | burst core |
| Hold V | climb out (Shift + hold V to eject) |

## Install

1. Install Minecraft 26.4.1 and NeoForge 26.4.1.5-beta (the official installer from neoforged.net).
2. Download `titans-0.1.0.jar` from this repository's **Releases** and put it in the instance's `mods` folder.
3. Optional, for performance and shaders (not included, get them from their own pages): Sodium 0.9.4, Lithium 0.27.1 and Iris 1.12.5 for 26.4.x.

A launcher profile that has worked: NeoForge 26.4.1.5-beta, game directory its own folder, JVM arguments `-Xmx4G -Xms1G`.

## Building

```
./gradlew build -PnoOptMods
```

The jar is `build/libs/titans-0.1.0.jar`. `./gradlew runGameTestServer -PnoOptMods` runs the in-game tests. `STATUS.md` and `HANDOFF.md` describe the state of the work.

## Rights

All rights reserved. This is a non-commercial fan project: it contains models, textures and designs derived from Titanfall (Respawn Entertainment / Electronic Arts). It is free, not for sale, and not affiliated with or endorsed by Respawn or EA.
