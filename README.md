# Venomous RB-0.0.1

Meteor Client addon with anticheat-bypass modules for Minecraft 26.3.

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3-3C8527?logo=minecraft&logoColor=white" alt="Minecraft 26.3">
  <img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk&logoColor=white" alt="Java 25">
  <img src="https://img.shields.io/badge/version-RB--0.0.1-green" alt="RB-0.0.1">
</p>

## Modules

| Module | Name | What it does |
| --- | --- | --- |
| Scaffold | `v-scaffold` | Grim/NCP-safe bridging: server-side pitch only (the yaw stays the camera's own), ray-gated placement on the movement packet's PRE phase, wall-clock cadence with the AntiCheat-Addition 238ms floor, managed edge sneak |
| MaceKill | `mace-kill` | Launches you above the target and slams down with the mace, or spoofs the fall with position packets (FakeFall) |
| MaceAura | `mace-aura` | Nearest-target mace aura with built-in nofall |
| Aimbot | `aimbot` | Moves the real camera towards a target in capped, grid-snapped steps: prediction, jitter, and aim-while-fighting gates |
| BowAimbot | `bow-aimbot` | Server-side bow/crossbow aim while drawing or charged; the camera stays yours, vanilla fires the shot |
| RodAimbot | `rod-aimbot` | Intercepts the rod cast, stages a grid-snapped server rotation, and fires the cast on the movement packet's PRE phase |
| TriggerBot | `trigger-bot` | Attacks whatever the crosshair sits on, at full charge, on a randomized delay; the ray dies on walls |
| AssertDominance | `assert-dominance` | Circles a target entity: smooth orbit, random teleports around it, or orbit through real movement physics |

Everything lives under the Venomous category.

None of these modules are invisible. On Grim the mechanisms themselves are the flag (velocity writes, positions through the world, rotations no mouse produced), so the safety logic protects the player, not the profile.

## Requirements

- Minecraft 26.3 with Fabric
- Meteor Client 26.3-SNAPSHOT
- Java 25

## Build

```bash
./gradlew build
```

The jar lands in `build/libs/`. Drop it in your `mods` folder next to the `meteor` jar.

## Changelog

**RB-0.0.1** (the reboot drop: eight modules ported from `old` and re-verified against 26.3)

## History

This is the reboot line, versioned `RB-x.y.z`. The pre-reboot source (Minecraft 26.2) lives on the [`old`](https://gitlab.com/international-duck-incorporated/Venomous/-/tree/old) branch and is frozen; modules are ported over from it one by one, cleaned up and re-verified against 26.3.

## License

GPL-3.0-or-later
