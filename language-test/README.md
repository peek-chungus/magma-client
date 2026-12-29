# Java or Rust?

How much does the programming language matter for the FPS? This test lets our client draw a piece of a new Minecraft world,
saves what it handed to the graphics card, and draws exactly that again with two small programs. One is written in Java, the
other in Rust. Everything else about the two is the same: the same steps in the same order, the same data in memory, the same
Vulkan calls. It is an experiment and not a new client.

The parts of the difference:

- **our client → our client that draws only the land:** no sky, clouds, mobs, particles, hand or menus on the screen.
- **→ small Java program:** no game around it. No ticks, no server, no sound, no other mods, and simpler code that only knows how
  to draw land.
- **→ small Rust program:** only the language.

So comparing the client directly with the Rust program would say little, because most of the difference is work that the small
program doesn't do.

## Not finished

Paused on 2026-12-29. The whole test ran in the cloud on Linux, with a graphics card made of software. There the lists of what is
in view and the results of all jobs are the same in both languages, the pictures of the two small programs are identical, and about 0.01% of
their pixels differ from the client's. It has never run on a real graphics card, so there are no FPS worth reading yet. On Windows, only the
Rust program was tried by itself, in Wine. `run-test.bat`, `pack-test.sh`, 2560x1440 and the view distance of 32 have not been tried.

## Run it

You need to own Minecraft. The test starts the game offline and never asks for your account.

Unzip `language-test.zip` on a Windows PC with a graphics card that can do Vulkan, and start `run-test.bat`. If the benchmark
already ran on this PC, its `cache` folder can be the first argument, and nothing has to be downloaded again:
`run-test.bat "C:\benchmark\cache"`. It should take about 20 minutes and closes by itself. Leave the PC alone meanwhile.
The result is `results/<date>/language-test.md`. It names your processor and graphics card, but nothing personal. The `.log`
files next to it can contain the name of your Windows user.

The land, the textures and the pictures belong to Minecraft. They are read from the game on your PC, stay in the folder `land`
and are deleted at the end. None of that is in this repository or in the zip.

`pack-test.sh` builds the zip. On Linux: put `small-rust` and `libsmall.so` into `programs` instead and run
`java --enable-native-access=ALL-UNNAMED LanguageTest.java` with Java 25.

## What happens

1. `mod/` is a small mod for Minecraft 1.21.11 with VulkanMod and our client. It makes a new world with the same seed every time,
   waits until everything is there, looks in four directions, and saves the land around the player, the camera and the textures.
   Then it measures the client: standing still in all four directions and looking around once, with the complete picture and with
   nothing but the land.
2. `java/` and `rust/` draw the same land from the same places, two rounds each, taking turns. They check that they found the same
   parts of the land in view, in the same order, with the same number of triangles as the client. The pictures of all
   three are compared pixel by pixel.
3. The same again, but the card is told to draw everything zero times. That is how fast it would go with an endlessly
   fast graphics card.
4. The Rust program runs once more under the name `javaw.exe`, because drivers can treat programs by their name.
5. Single jobs that the processor has in Minecraft, without drawing anything: finding what is in view, listing it for the card, moving
   the arms and legs of mobs, turning blocks into faces, working out the shape of new land. In Java, in Rust, and in Rust called
   from Java. All have to come to the same result.

The scenes are 2560x1440 and 854x480 at a view distance of 12 chunks, and 854x480 at 32 chunks. The small window hardly gives
the card anything to do, so there the processor decides.

## What gets measured

*Main thread works* is the time of a frame without waiting for the graphics card. *Its processor time* only counts when the thread
really ran. *Card* is measured by the card itself. "Looking around" is one slow turn, "standing still" the average of the four directions.
A client finds out what is in view again only when it has to (`KeptView` in our client). The small programs do that the same way.

## The saved files

All numbers are little endian. A section is 16 x 16 x 16 blocks. An area is 8 x 8 x 8 sections that are drawn together.

`land.bin`

- int `0x444E414C`, int version 1
- int width and int height of all land in sections, 3 ints lowest corner in blocks
- int color format and int depth format (Vulkan's numbers), int pictures of the window, int frames that are worked on at once
- int number of areas, int number of layers, one int for each layer: 0 solid, 1 cutout, 2 see-through, 3 string
- for each section, along y first, then x, then z: long with 8 bits for each side that say which other sides can be seen
  through it, int area or -1, short place in the area (x + 8 * y + 64 * z), short 1 if there is anything in it
- for each area: 3 ints lowest corner, 512 ints where each section is and 512 floats how far it has faded in, and then
  - for each layer: 512 sections with 7 sides each (east, up, south, west, north, any, down) with 4 ints each: how many indices, the
    first index, the first corner, the place of the section. Then long number of bytes, and that many bytes of corners (16 each)
  - long number of bytes, and that many bytes of indices (2 each) for see-through faces, which are sorted by distance

`views-854x480.bin`

- int `0x57454956`, int version 1, int width, int height, int number of views
- for each view: float yaw, float pitch, 3 doubles eyes, 16 floats rotation, 16 floats projection, 4 floats color of the fog
  - int number of layers, for each: int layer, int areas, int draws, long indices, and two times int length and that many bytes, which are
    the values for the two programs on the card
  - int number of sections in view, for each: int area, int place

`textures.bin`

- int `0x54584554`, int version 1, int how far textures get sharpened at flat angles
- two textures, all blocks and the light: int width, int height, int number of sizes, int format, int bytes per pixel, and the pixels of
  each size

`terrain.vert.spv` and `terrain.frag.spv` are the two programs for the card, as the client compiled them.
