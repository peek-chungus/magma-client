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
- Less input delay: the mouse is read again right before each frame is drawn. On 1.21.11 without VulkanMod, fewer finished frames wait in line too
- Smooth motion: movement is drawn at the exact time of each frame, not rounded to a millisecond
- Fewer freezes: gets menus, blocks, mobs and shaders ready while you are on the title screen, not the moment you first need them.
  On 1.21.11 with Vulkan it also makes clouds and drawing settings in the background, and updates chunks a few per frame
- Shaders with one click, on every version. [Iris](https://modrinth.com/mod/iris) runs real shader packs, and three looks come along:
  MakeUp, Mellow and Glimmer. They cost nothing until you turn them on, because the game only loads Iris after that. On 1.21.11 with
  Vulkan no mod can run shader packs, so while shaders are on, that game draws with Sodium and OpenGL instead
- Quicker start: uses spare processor cores before the title screen, keeps work from the last start, and skips most of the logo fade. It also asks Windows for full speed while the game loads, because behind another window Windows may move it to slow cores.
  With the Prism files, a small program sometimes works on for about ten seconds after you close the game: the first time, and
  after updates. It gets the game's code ready for the next start, in a file of about 150 MB in the game's folder
- Faster world loading: while you are still in the menus, the game loads what your worlds need and already makes the next new one.
  In your own worlds it also loads the land at the other end of a Nether portal while you stand in it, and at your spawn point
  while you look at "You died!" New land around you is there sooner too: more of it is made at the same time, by more of your
  processor's cores, and each piece takes less work
- Background FPS limit, particle reducer
- Busy servers: works out the sidebar, the player list and the names over players once per game tick instead of every frame, and redraws enchanted icons at most 60 times a second
- Faster drawing: finds out what is in view once for several frames, works out the hotbar, hearts and texts on the screen at most about 300 times a second, leaves out the texture filter and the dark edge of the screen where they change nothing, skips the sides of items and (on 1.21.11 with VulkanMod) mobs that you can't see, and does less work for texts, items, item frames, mobs, players and their heads, particles, rain, the F3 screen and see-through things, without changing how anything looks
- Auto-tune: looks at your PC on first launch, suggests turning down what is too heavy for it, and changes settings
  only if you say yes. One button for a low-end mode, and one to undo. What it finds out about your PC stays on your PC
- A built-in benchmark that saves its results, and a baseline mode (`-Dpneumono.baseline=true`) to compare against

It has no combat or movement cheats, and it adds no network packets of its own. Fullbright and fog
thinner than normal are off by default because some servers do not allow them.

## Install (Windows)

There is no public release yet. Once there is one, this is how to install it. Mac support may come later.

You need a Minecraft: Java Edition account and [Prism Launcher](https://prismlauncher.org/download/), which signs you in and starts the game.

1. Go to the [latest release](https://github.com/peek-chungus/pneumonoultramicroscopicsilicovolcanoconiosis/releases/latest),
   download `Pneumono-Setup.exe` and open it. Windows warns about it, because it has no paid signature yet.
   [Below](#why-you-can-trust-it) is how to check that the file is really ours.
2. Pick a version and press **Play**. The first time takes a while, because Prism asks you to sign in with Microsoft and downloads Minecraft.

The launcher sets up the mod loader (Fabric) and our mods by itself, and gets mods, resource packs and shader packs from Modrinth for you:
search, click **Add**, play. It says so if two mods can't run together. New versions of the launcher, the client and its mods come by
themselves. [`launcher/`](launcher/) says how it works.

### With only Prism Launcher

1. Open Prism and sign in with Microsoft, if you have not already.
2. Go to the [latest release](https://github.com/peek-chungus/pneumonoultramicroscopicsilicovolcanoconiosis/releases/latest)
   and download `Pneumonoultramicroscopicsilicovolcanoconiosis-26.4.1.zip`, or the `1.21.11` one. Do not unzip it.
   The `1.21.11` one uses Vulkan. If it crashes or looks wrong, or you want Xaero's Minimap, get `1.21.11-sodium` instead.
3. In Prism, click **Add Instance**, then **Import**. Choose the file, or paste the link. Click **OK**.
4. Select it and click **Launch**. The first start takes a while because it downloads Minecraft.

It updates itself: while you play, it looks for a new version, and the next click on Launch installs it. Your worlds, settings and any mods
you add are left alone.

For shaders, press Right Shift in the game, click **Shaders** on the Game tab and restart the game. From then on the tile switches
them right away. If they are off when you close the game, the next start leaves them out completely. A right click on the
tile opens the list of shader packs, and you can get more of them in Prism: select the game, click **Edit** and open **Shader packs**.
The first time you enter a world, the Nether or the End, Iris needs a moment to prepare the shaders, and the game stands still for that.

If you use the Modrinth App, download the `.mrpack` file and open it there. That one does not update itself, and it
cannot set Java options. For fewer stutters, add these in the app's Java arguments for that game: `-XX:+UseZGC` on 26.4.1, or
`-XX:+UseZGC -XX:+ZGenerational` on 1.21.11. It also comes without shaders. For `26.4.1` and
`1.21.11-sodium` you can add the Iris mod in the app.

### Why you can trust it

- You sign in to Prism, never to us. Nothing here asks for your password, and our launcher never looks at Prism's accounts.
- Minecraft comes from Mojang, and the other mods come from Modrinth. We do not re-upload them.
- Every download is checked against a fingerprint, and a changed file is refused. The ones of our own files are in this repository, in the
  `pack` branch and in the launcher. For mods that you add in the launcher, Modrinth says what they are.
- GitHub builds the files from the code you see here. [`pack/`](pack/) has the script and the full mod list. GitHub also signs which
  commit each file was made from. With [GitHub's command line tool](https://cli.github.com/) you can check a download yourself:
  `gh attestation verify <file> --repo peek-chungus/pneumonoultramicroscopicsilicovolcanoconiosis`

### What it connects to

Minecraft talks to Mojang and to the server you join, with or without this client. We recorded every connection while each pack
started and joined a server. With what the updater downloads, this is everything else:

| Where | When | What for |
|---|---|---|
| `raw.githubusercontent.com` | Once while you play, and at some starts | Our client looks for a new version of itself. It only downloads a small file and sends nothing about you |
| `cdn.modrinth.com` and `github.com` | At the first start and when there is an update | The updater downloads the mods and our client |
| `api.modrinth.com` | At every start of the `1.21.11` pack | VulkanMod looks for a new version of itself. It sends your Minecraft version |

Our launcher connects to these, and starts Prism Launcher, which gets Minecraft and signs you in:

| Where | When | What for |
|---|---|---|
| `raw.githubusercontent.com` and `github.com` | When you open it | It looks for a new version of itself and downloads it. It sends nothing about you |
| `api.modrinth.com` and `cdn.modrinth.com` | When you look at mods or packs, and when something has to be downloaded | It sends what you search for, your Minecraft version and the fingerprints of the mods and packs you added, to find newer versions of them |

The EntityCulling mod can send crash reports to its author (`ingest.de.sentry.io`), but only if you allow it. It is off in our packs.
Mods that you add yourself may connect to other places.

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
| `updater/` | A small program in those files that starts the updater only when there is something to update |
| `launcher/` | Our launcher for Windows, written in Rust. It has a README of its own |
