# Beta Player List (Babric / Minecraft b1.7.3)

A small client-side Babric mod for Minecraft beta 1.7.3 that shows a modern-style player list overlay while holding **Tab**.

## Features
- Hold **Tab** to show the player list overlay
- Shows player names from the current world (sorted)
- Highlights your own name
- Hides when a screen/menu is open

## Build

```bash
./gradlew build
```

Output jar: `build/libs/beta-player-list-1.0.0.jar`

## Install

Drop `beta-player-list-1.0.0.jar` into your Babric/Fabric Loader (b1.7.3) instance `mods` folder.

## Notes / Limitations
- Client-side only.
- Beta 1.7.3 does not have modern tab-list networking. The list is based on player entities currently known to the client world, so on multiplayer it may only show players that are currently loaded/tracked nearby (not necessarily every online player).
- No extra keybind config (uses the Tab key).
