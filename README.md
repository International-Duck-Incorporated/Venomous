# Venomous

Venomous is a Meteor Client addon for Minecraft, developed by International Duck Incorporated.

## Reborn

**Development build `0.1.20-beta.1`**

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

The Venomous category contains 24 modules. Venom Auto Totem, Venom Auto Armor, Venom Auto Tool and Venom Velocity defer to their Meteor equivalents when those are enabled.

- Aimbot, Trigger Bot and Mace Kill share player checks. Anti Bot adds a spawn delay and optional roster and creative checks. The roster check can reject legitimate players on servers that omit their player info.
- Target Strafe follows Aimbot's current target or uses the crosshair when Aimbot is off. It works on the ground and in the air without requiring attack held by default. Bridge and Assert Dominance take movement priority.
- Venom Velocity defaults to keeping 50% of horizontal changes and 100% of vertical changes. Packet mode scales absolute motion, including pushes unrelated to combat.
- Bridge supports Standard and GodBridge. Release back to rearm automatic pitch after moving the mouse. Enable diagnostics for placement messages. Edge recovery only works while grounded.
- Venom Auto Totem moves the previous offhand item to the totem's slot. Venom Auto Tool searches the hotbar and restores the original slot on attack release.
- Venom Auto Armor fills empty slots by default. Enable `upgrade` to compare defense, toughness, protection enchantments and durability. The default durability reserve is 5%. Equipped Elytra and named gear stay equipped. Replacing enchanted pieces and preferring Elytra are separate options.
- Inventory Cleaner starts with an empty junk list and preview enabled. **Turning off preview drops one matching stack per second.** It ignores the hotbar, equipment and modified stacks. Meteor Inventory Tweaks pauses cleaning.

### Camera and placement

Set **Turn Speed** in Surround, Auto Trap, Auto Mine, Auto Farm, Pearl Escape, Bucket Clutch or Venom Crystal Aura. Each module remembers its own limit from 1 to 60 degrees per tick. The default is 20, or 36 for Bucket Clutch. The camera accelerates into a turn and slows near the target. Moving the mouse during a turn pauses automatic aiming for half a second at normal tick rate.

Block placement waits for the crosshair and a fresh line-of-sight check to agree on the block and face. Keep the intended support visible. Lower speeds give you longer to see the turn but can miss a falling or moving target. Bridge has separate speed controls under **Timing and recovery**.

### Automation

- **Auto Eat** uses hotbar food at 14 hunger or lower, or early at low health. Regular golden apples require opt-in.
- **Auto Refill** swaps low hotbar stacks with larger matching inventory stacks. Enter slot numbers such as `139` to restrict it to slots 1, 3 and 9.
- **Auto Mine** starts at the crosshair when the block list is empty. Choose a list to mine nearby visible matches, or enable `vein` to follow connected blocks of the first type. It stops at 16 blocks by default.
- **Auto Farm** harvests mature wheat, carrots, potatoes and beetroot with the appropriate planting item in your hotbar. Enable `collect` for short steps toward produce on level farm ground.
- **Auto Fish** casts the selected rod, reels in on a bite and recasts. Aim at open water before enabling it.
- **Surround** builds around your feet when threats approach. Enable `always` to build immediately. **Auto Trap** attempts to enclose a nearby opponent. Both use obsidian or crying obsidian from the hotbar by default. Obstructions can leave sides or the roof open.
- **Pearl Escape** previews a route away from a nearby threat. Enable **Armed** to spend one hotbar pearl per danger episode. By default it requires more than 6 HP and at most 10 HP including absorption. The landing is an estimate and pearl damage can leave you vulnerable.
- **Bucket Clutch** aims at the predicted landing spot on drops of five blocks or more and tries water or hay from your hotbar. Hay only reduces damage. Neither option guarantees survival.

### World previews

**World Preview** is on by default in the modules below. Turn it off in any one module to hide its marker. Terrain occludes the markers. They hide while menus are open or the HUD is hidden.

- **Aimbot** draws a mint ring at the locked target’s feet. **Trigger Bot** adds a gold inner ring around its valid crosshair target. **Mace Kill** marks the target in coral during a slam or burst and briefly after a strike.
- **Target Strafe** and **Assert Dominance** draw the chosen radius as a dashed blue circle. Target Strafe turns it red if neither direction is safe.
- **Bridge** highlights the next gap in gold, a blocked gap underfoot in red and a confirmed placement in mint. This works in Standard and GodBridge.
- **Venom Auto Tool** highlights the shape of the block being mined. Mint means the selected tool is fast and meets the durability and harvest checks. Gold means it falls short.
- **Auto Potion** marks your feet while lining up a throw.
- **Surround**, **Auto Trap**, **Auto Mine**, **Auto Farm** and **Bucket Clutch** highlight their working block. **Pearl Escape** shows the projected path and landing.

### Spear Kill

Hold a spear in your main hand and enable **Spear Kill**. It targets visible players by default, respects friends and Anti Bot, and keeps its target while eligible. Change **Targets** to include mobs. The default search covers eight blocks in a 70° cone.

- **Auto** jabs at full cooldown within the spear's reach. For a farther target, release movement keys to let it wind up and advance across clear, level ground. It stops the advance when the target takes damage. Expect to finish closer to the target.
- **Jab** leaves movement to you. **Charge** only starts outside jab reach. Each spear uses its own charge timing.
- **Turn Speed** defaults to 12° per tick. **Charge Speed** defaults to 0.85 blocks per tick. The target ring is gold while aiming, blue during a charge and mint for a strike.

Switching away from the spear, moving manually or losing the target interrupts an automatic charge. Bridge and Assert Dominance take priority. A gap or obstruction blocks the advance. The module checks for excluded entities along the piercing attack line. Moving targets and server movement corrections can still cause misses.

### Venom Crystal Aura

**Blasts can destroy terrain and hurt nearby players and creatures.** The module pauses when Meteor Crystal Aura or Bridge is active, the HUD is hidden, or you are using menus, attacking, mining or using items.

1. Stand near an exposed obsidian or bedrock block. The module looks for the nearest valid player or hostile mob within nine blocks and highlights a reachable site. Friends and Anti Bot filters apply to players. `auto-switch` is on by default and temporarily selects an End Crystal from your hotbar to place. With it off, hold one in either hand. Breaking existing crystals never needs one.
2. Read the preview below the crosshair. It shows estimated damage to the target, damage to you and your remaining HP including absorption. Two HP equal one heart. Red means a blocked blast, amber means a requirement is missing and green means the configured checks passed.
3. Hold **V** (`action-key`) to place or break crystals. Release to preview only. Existing reachable crystals take priority. The module checks the site, target and damage again before each action.

Defaults require at least 6 HP of target damage, at most 6 HP of self damage and at least 6 HP left. `action-delay` defaults to six ticks. These estimates cover the immediate blast. Knockback, falls and other damage can still hurt you.

**Totem Override is on by default.** Holding a Totem of Undying in either hand allows placement and breaking above the self-damage limit, below the health reserve or even at lethal damage. The amber **Totem override** label means the action can proceed and may consume your totem. The HP estimate is before totem activation. Put the totem away or turn off `totem-override` to restore all three checks. A spare totem in your inventory does not count.

### Auto Potion

Put splash potions in your hotbar or offhand and enable **Auto Potion**. At 60% health or less (excluding absorption), it throws Instant Health at your feet. If none is available, it uses Regeneration unless that effect is already active. The default delay is 10 ticks between throws.

`look-ticks` controls how long it takes to look down and back up. The default is four ticks each way (about 0.2 seconds before the throw). The hotbar switches only for the throw. Moving the mouse vertically takes control of the camera and cancels any pending throw. Yaw stays under your control.

Auto Potion waits for solid footing and pauses while Bridge is enabled, a menu is open, or you are attacking, mining or using an item. Venom Auto Totem gets the first inventory action. Auto Potion never moves items into the offhand.

Fire Resistance, Strength and Speed are off by default. Fire Resistance only triggers while burning or in lava. Enabling Strength or Speed consumes another splash potion whenever the effect wears off, even outside combat.

### GodBridge

Select **GodBridge**, face away from the direction you want to build, and hold **S** on solid ground. With `auto-yaw` and `auto-pitch` enabled (the defaults), Bridge chooses the nearest cardinal direction, turns the camera diagonally and supplies the matching strafe through each jump. Release **S** to restore your starting yaw.

Set **Yaw Speed** to limit horizontal alignment (default 20 degrees per tick). Backing pauses during alignment. For vertical speed, choose **Custom** under **Profile** and set **Pitch Speed**. Turning the camera horizontally, strafing or sneaking hands yaw control back to you until you release **S**. To line up manually, disable `auto-yaw` and use **S+A** or **S+D** at yaw ±45° or ±135° (within 1°).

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

The build produces `build/libs/venomous-0.1.20-beta.1.jar`.

## Source

- [GitLab](https://gitlab.com/international-duck-incorporated/Venomous)
- [GitHub](https://github.com/International-Duck-Incorporated/Venomous)

Based on the [Meteor Addon Template](https://github.com/MeteorDevelopment/meteor-addon-template/tree/c2a7075).

## License

[GNU General Public License v3.0 or later](LICENSE).
