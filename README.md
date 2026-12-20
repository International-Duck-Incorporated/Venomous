# Venomous

Venomous is a Meteor Client addon for Minecraft, developed by International Duck Incorporated.

## Reborn

**Development build `0.1.14-beta.1`**

The Reborn rewrite is now on `main` on both GitHub and GitLab. This is a beta, not a stable release.

- Updated to Minecraft 26.3 and Java 25.
- Reworked combat and movement modules.
- Reorganized the addon source and added automated unit tests.
- Run `gradlew.bat test` or `./gradlew test` for the local test suite.

Some legacy features have not been carried over. The earlier implementation remains available in the `old` branch. In-game compatibility and behavior have not been fully verified.

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | 26.3 |
| Java | 25 |
| Fabric Loader | 0.19.5 |
| Meteor Client | 26.3 snapshot |

Use only in environments where the server rules permit the addon.

## Modules

The Venomous category contains 12 modules. Venom Auto Totem, Venom Auto Armor, Venom Auto Tool and Venom Velocity defer to their Meteor equivalents when those are enabled.

- Aimbot, Trigger Bot and Mace Kill share player checks. Anti Bot adds a spawn delay and optional roster and creative checks. The roster check can reject legitimate players on servers that omit their player info.
- Target Strafe follows Aimbot's current target or uses the crosshair when Aimbot is off. Hold attack on level ground. Bridge and Assert Dominance take movement priority.
- Venom Velocity defaults to keeping 50% of horizontal changes and 100% of vertical changes. Packet mode scales absolute motion, including pushes unrelated to combat.
- Bridge supports Standard and GodBridge. Release back to rearm automatic pitch after moving the mouse. Enable diagnostics for placement messages. Edge recovery only works while grounded.
- Venom Auto Totem moves the previous offhand item to the totem's slot. Venom Auto Armor fills empty slots by default. Optional upgrades preserve named or enchanted armor and Elytra. Venom Auto Tool searches the hotbar and restores the original slot on attack release.
- Inventory Cleaner starts with an empty junk list and preview enabled. **Turning off preview drops one matching stack per second.** It ignores the hotbar, equipment and modified stacks. Meteor Inventory Tweaks pauses cleaning.

### GodBridge

Select **GodBridge**, face away from the direction you want to build, and hold **S** on solid ground. With `auto-yaw` and `auto-pitch` enabled (the defaults), Bridge chooses the nearest cardinal direction, turns the camera diagonally and supplies the matching strafe through each jump. Release **S** to restore your starting yaw.

Turning the camera horizontally, strafing or sneaking hands yaw control back to you until you release **S**. To line up manually, disable `auto-yaw` and use **S+A** or **S+D** at yaw ±45° or ±135° (within 1°).

Jump rhythm defaults to seven blocks before the first jump and eight thereafter. Set `jump-every` to 6–8 or disable `jump-rhythm`. Automatic jumps require auto-pitch, four available blocks, headroom, delay of at most two ticks, and a pitch threshold of at most 75°. Test over a short drop before relying on it. A missed placement while airborne can still cause a fall.

## Building

Windows:

```powershell
.\gradlew.bat build
```

Linux and macOS:

```sh
./gradlew build
```

The build produces `build/libs/venomous-0.1.14-beta.1.jar`.

## Source

- [GitLab](https://gitlab.com/international-duck-incorporated/Venomous)
- [GitHub](https://github.com/International-Duck-Incorporated/Venomous)

Based on the [Meteor Addon Template](https://github.com/MeteorDevelopment/meteor-addon-template/tree/c2a7075).

## License

[GNU General Public License v3.0 or later](LICENSE).
