# Visbarrier for Minecraft 26.3 (Fabric)

Toggle barrier block visibility. This is the Minecraft 26.3 version of
[Visbarrier](https://github.com/gotmemes/visbarrier).

Requires [Fabric API](https://modrinth.com/mod/fabric-api) and
[OneConfig](https://modrinth.com/mod/oneconfig).

Recommended: [Continuity](https://modrinth.com/mod/continuity), for connected textures.
With Sodium, use 0.9.4 or newer: on 0.9.2, "Use Block Face Culling" hides some connected barriers
from certain angles.

## Features

- **Keybind toggle:** press `` ` `` (grave) to show or hide every barrier in render distance. Rebind it in
  OneConfig → Visbarrier. Barriers always start hidden when you launch the game.
- **Connected textures:** with Continuity installed, adjacent barriers join into one bordered
  shape. Without it, each barrier shows its own border.
- **No world reload:** toggling re-meshes only the chunk sections that contain barriers, nearest
  first. The rest of the world never blinks or fades back in.
- **Toggle notification:** `[Visbarrier] Barrier Visibility: ON/OFF` above the hotbar, which you
  can turn off.
- **Clean view:** barrier marker particles (creative, holding a barrier) are hidden while barriers
  are visible. Turn off "Hide Barrier Particles" to keep them.
- **Master toggle:** switching Visbarrier off in OneConfig hides barriers and disables the key and
  `/visbarrier`.

## Commands

| Command | Alias | Effect |
|---|---|---|
| `/visbarrier` | | Toggle barrier visibility |
| `/visbarrier notify` | `/visbarrier n` | Toggle keybind notifications |
| `/visbarrier config` | | Open the settings page |

## Customization

Override the barrier with a resource pack:

- **Texture:** `assets/minecraft/textures/block/barrier.png`
- **Model:** `assets/minecraft/models/block/barrier.json`
- **Connected-texture tiles:** `assets/minecraft/optifine/ctm/barrier/0.png` … `4.png` and
  `barrier.properties` (OptiFine `ctm_compact` format, read by Continuity)

## Credits

Visbarrier v2 was originally forked from
[Diabet/olvend's barrier mod](https://github.com/olvend/VisibleBarriers) (MIT License).
