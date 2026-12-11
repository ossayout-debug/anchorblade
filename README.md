# Anchorblade (Fabric, Minecraft 26.2)

An original Anchorblade-style weapon for Fabric 26.2.

- **Left-click / mine:** behaves like a netherite pickaxe (and a heavy melee weapon).
- **Right-click (either hand):** throw it. Dual-wielding two works.
  - Hit a mob: damage + big knockback.
  - Hit a block: shockwave that knocks back everything nearby, **including you**. Throw it at your own feet to pogo-jump.
  - It returns to your inventory afterwards (or drops where it landed).
- **Reeling enchantment:** hit a mob to pull it to you, hit a block to pull yourself to it (grapple). Get it with `/enchant @s anchorblade:reeling` or the enchanting table.
- **Recipe:** 5 iron ingots, 1 iron nugget, 1 stick (see `data/anchorblade/recipe/anchorblade.json`).
- **Get it fast:** `/give @s anchorblade:anchorblade`

## Building the jar

You need JDK 25 and Gradle 9.1+ (or any Gradle the current Loom supports).

    gradle build

The mod is `build/libs/anchorblade-1.0.0.jar` (ignore the `-sources` jar). Put it in your `mods` folder together with Fabric API for 26.2.

### No local setup? Use GitHub

Create an empty GitHub repo, upload everything in this folder, open the **Actions** tab, and download the `anchorblade-jar` artifact once the `build` run finishes. The workflow is in `.github/workflows/build.yml`.

## Tuning

All the numbers live at the top of `src/main/java/com/anchorblade/AnchorbladeEntity.java`
(`DIRECT_DAMAGE`, `DIRECT_KNOCKBACK`, `SHOCKWAVE_RADIUS`, `SHOCKWAVE_STRENGTH`, `REEL_STRENGTH`).
Mining/melee stats are in `ModItems.java`.

This is original code and art. It reproduces the publicly described mechanics of the Anchorblade idea, not any other mod's code or textures.
