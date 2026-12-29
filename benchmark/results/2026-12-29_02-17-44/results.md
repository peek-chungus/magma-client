# Benchmark results

- Computer: Intel(R) Xeon(R) Processor @ 2.30GHz, 4 threads, 13 GB memory, Linux 6.18.44-fc-v5796 amd64
- Graphics: Vulkan, llvmpipe (LLVM 20.1.2, 256 bits) / OpenGL, llvmpipe (LLVM 20.1.2, 256 bits)
- 5 counted rounds per setup, a different world each round, render distance 12, 1280x720 window, no FPS limit, no VSync
- Our client is commit 914c16e
- Cloud machine with no graphics card: the processor also draws the picture, so load times are longer than on a real PC and FPS was not measured

Each cell is the middle value of the rounds, then (lowest to highest). The percentage compares with normal Minecraft on the same world, and is the middle one of the rounds.

## Minecraft 26.4.1

| | Normal Minecraft | Our client's mods without ours | Our client |
|---|---|---|---|
| Start the game (s) | **10.8** (10.3 to 12.0) | **13.7** (12.8 to 15.0) +26% | **13.6** (12.9 to 15.5) +24% |
| New world, Create pressed right away (s) | **8.40** (7.99 to 8.77) | **8.54** (8.44 to 10.74) +7% | **8.34** (7.98 to 8.63) same |
| New world, after 5 s on the Create screen (s) | **8.65** (8.14 to 9.80) | **8.79** (8.56 to 9.84) +3% | **7.89** (6.98 to 9.09) -7% |
| Chunks loaded when you can move, right away | **70** (50 to 93) | **86** (67 to 100) +16% | **65** (50 to 87) -4% |
| Chunks loaded when you can move, after 5 s | **81** (74 to 93) | **86** (72 to 96) -5% | **69** (56 to 81) -25% |
| New world until the whole view is drawn, right away (s) | **20.5** (18.6 to 20.9) | **20.5** (19.4 to 22.7) same | **19.6** (19.3 to 21.2) same |
| New world until the whole view is drawn, after 5 s (s) | **21.4** (19.3 to 23.0) | **20.8** (19.8 to 21.2) -4% | **19.5** (18.7 to 20.9) -4% |

## Minecraft 1.21.11

| | Normal Minecraft | Our client's mods without ours | Our client |
|---|---|---|---|
| Start the game (s) | **9.0** (8.6 to 10.6) | **11.2** (10.6 to 13.1) +23% | **11.6** (10.6 to 13.8) +26% |
| New world, Create pressed right away (s) | **10.08** (8.58 to 11.03) | **10.49** (9.39 to 10.82) -1% | **9.28** (7.53 to 10.34) -11% |
| New world, after 5 s on the Create screen (s) | **9.69** (9.31 to 11.42) | **10.14** (9.44 to 12.48) +5% | **8.32** (7.36 to 10.83) -18% |
| Chunks loaded when you can move, right away | **37** (25 to 49) | **40** (26 to 44) +4% | **25** (25 to 39) -4% |
| Chunks loaded when you can move, after 5 s | **44** (26 to 49) | **49** (26 to 49) same | **25** (25 to 38) -16% |
| New world until the whole view is drawn, right away (s) | **33.2** (27.3 to 50.5) | **30.1** (27.8 to 33.5) -16% | **32.8** (26.5 to 33.1) -17% |
| New world until the whole view is drawn, after 5 s (s) | **34.9** (31.3 to 45.8) | **28.1** (27.1 to 38.2) -16% | **29.0** (25.1 to 33.5) -17% |
