# Pneumonoultramicroscopicsilicovolcanoconiosis Client

A Minecraft client for people who want high FPS and an honest answer about how high. It is a Fabric mod, so it runs
next to your other Fabric mods.

**Status:** early. It works in singleplayer and on multiplayer servers, on Minecraft 26.4.1 and 1.21.11. There are no FPS
claims here until they have been measured against normal Minecraft.

## Features

- One menu for everything (Right Shift): a tile for each feature that glows while it is on, search by typing, and a drag-and-drop HUD editor
- Its own title screen with a moving volcano, and five themes that recolor every client menu
- HUD presets you can share as a line of text. A shared preset can only change which HUD boxes show, where, and how big
- HUD: FPS with 1% low, CPS, keystrokes, coordinates, ping, armor, potion timers, clock, saturation, item counter
- Zoom (hold C, scroll to change), fullbright, low fire, block outline color, your own crosshair, sprint and sneak toggle
- Sidebar you can shrink, move or hide, and a chat that scrolls back 1000 lines
- Server lock: features that Hypixel or MCC Island do not allow turn themselves off while you play there
- Motion blur that lasts equally long at any FPS, a live fog editor, and six capes that only you can see
- Less input delay: the mouse is read again right before each frame is drawn, and fewer finished frames wait in line
- Smooth motion: movement is drawn at the exact time of each frame, not rounded to a millisecond
- Faster new-world loading, a short logo fade at the start, background FPS limit, particle reducer
- Busy servers: works out the sidebar and player list once per game tick instead of every frame, and redraws enchanted icons at most 60 times a second
- Faster drawing: skips the sides of items that face away from you, and does less work for particles and see-through things, without changing how anything looks
- Auto-tune: looks at your PC on first launch, suggests turning down what is too heavy for it, and changes settings
  only if you say yes. One button for a low-end mode, and one to undo. What it finds out about your PC stays on your PC
- A built-in benchmark that saves its results, and a baseline mode (`-Dpneumono.baseline=true`) to compare against

It has no combat or movement cheats, and it adds no network packets of its own. Fullbright and fog
thinner than normal are off by default because some servers do not allow them.

## Install (Windows)

There is no public release yet. Once there is one, this is how to install it. Mac support may come later.

You need a Minecraft: Java Edition account and [Prism Launcher](https://prismlauncher.org/download/).

1. Open Prism and sign in with Microsoft, if you have not already.
2. Go to the [latest release](https://github.com/peek-chungus/pneumonoultramicroscopicsilicovolcanoconiosis/releases/latest)
   and download `Pneumonoultramicroscopicsilicovolcanoconiosis-26.4.1.zip`, or the `1.21.11` one. Do not unzip it.
   The `1.21.11` one uses Vulkan. If it crashes or looks wrong, or you want Iris shaders, get `1.21.11-sodium` instead.
3. In Prism, click **Add Instance**, then **Import**. Choose the file, or paste the link. Click **OK**.
4. Select it and click **Launch**. The first start takes a while because it downloads Minecraft.

It updates itself every time you click Launch. Your worlds, settings and any mods you add are left alone.

If you use the Modrinth App, download the `.mrpack` file and open it there. That one does not update itself, and it
cannot set Java options. For fewer stutters, add these in the app's Java arguments for that game: `-XX:+UseZGC` on 26.4.1, or
`-XX:+UseZGC -XX:+ZGenerational` on 1.21.11.

### Why you can trust it

- You sign in to Prism, never to us. Nothing here asks for your password.
- Minecraft comes from Mojang, and the other mods come from Modrinth. We do not re-upload them.
- Every download is checked against a fingerprint in this repository's `pack` branch, and a changed file is refused.
- GitHub builds the files from the code you see here. [`pack/`](pack/) has the script and the full mod list.

## Build

You need Java 25.

```
./gradlew build                      # builds the mod for every version and runs the unit tests
./gradlew :mc26:runClient            # starts the game with the mod
./gradlew :mc26:runClientGameTest    # plays the game by itself: singleplayer, then a multiplayer server
```

Each version's jar ends up in its own `build/libs/`.

| Folder | What is in it |
|---|---|
| `core/` | Settings, config, HUD positions and statistics. Plain Java, no Minecraft |
| `common/` | Features, HUD, menus and game tests, shared by every version |
| `mc26/` | What is specific to Minecraft 26.4.1 |
| `mc1.21.11/` | What is specific to Minecraft 1.21.11 |
| `pack/` | Makes the files people install |
