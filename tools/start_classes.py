#!/usr/bin/env python3
"""Makes the class lists in <version>/src/main/resources/pneumono that "Quick start" works with.

Outdated lists do no harm, they only help less. Make them again after an update of Minecraft or of the mods in the packs:

1. Start the packaged game, not the development one, with these Java options, and close it on the title screen:
     -Dpneumono.startAhead=false -Xlog:class+load=debug,class+init=info:file=start.log:uptime,tid:filecount=0
2. python3 tools/start_classes.py start.log mc1.21.11/src/main/resources/pneumono [mappings.tiny]
   1.21.11 needs the last one, because its class names are not readable. Gradle keeps it in
   ~/.gradle/caches/fabric-loom/1.21.11/loom.mappings.*/mappings.tiny

start-shared.txt names what the data fixer shares with the rest of the game. Those classes have to be ready before the data fixer
can be set up on its own thread. start-libraries.txt is the same for the step that loads the libraries, which only 26.4.1 has.
start-ahead.txt names the game classes needed before the title screen, in the order they are needed. The numbers after a class are
the lines of its parents.
"""
import re
import sys

LOADED = re.compile(r"\[[\d.]+s\]\[(\d+)\] (\S+) source: (\S+)")
PARENTS = re.compile(r"\[[\d.]+s\]\[(\d+)\]  klass: (0x\w+) super: (0x\w+)(?: interfaces:((?: 0x\w+)+))?")
USED = re.compile(r"\[[\d.]+s\]\[(\d+)\] \d+ Initializing '([^']+)'")
GAME = ("net.minecraft.", "com.mojang.")
# The JDK, Fabric Loader and Mixin are loaded elsewhere and don't get in the way of each other.
LIBRARIES = GAME + ("com.google.", "it.unimi.dsi.", "org.apache.commons.", "org.joml.", "net.caffeinemc.")
FIXER_ONLY = ("com.mojang.datafixers.", "net.minecraft.util.datafix.", "net.minecraft.util.filefix.")
LIBRARY_LOADER = "com.mojang.blaze3d.platform.NativeLibrariesBootstrap"
LOADER_ONLY = (LIBRARY_LOADER, "com.mojang.renderpearl.")
AFTER_LIBRARIES = "net.minecraft.client.telemetry.events.GameLoadTimesEvent"


def read(path):
    """Classes in the order they were loaded, as (name, thread, jar, parents), and the order in which they were first used."""
    loaded, used, names, pending = [], [], {}, {}
    with open(path, encoding="utf-8", errors="replace") as log:
        for line in log:
            if m := LOADED.match(line):
                pending[m[1]] = (m[2], m[3])
            elif m := PARENTS.match(line):
                if m[1] in pending:
                    name, source = pending.pop(m[1])
                    names[m[2]] = name
                    parents = [names[p] for p in [m[3], *(m[4] or "").split()] if p in names]
                    loaded.append((name, m[1], source, parents))
            elif m := USED.match(line):
                used.append((m[2].replace("/", "."), m[1], len(loaded)))
    return loaded, used


def readable_names(path):
    names = {}
    with open(path, encoding="utf-8") as mappings:
        for line in mappings:
            if line.startswith("c\t"):
                _, _, short, long = line.rstrip("\n").split("\t")
                names[short.replace("/", ".")] = long.replace("/", ".")
    return names


def shared(loaded, used, main_thread, names):
    """What was loaded or first used on the main thread while it set up the data fixer and tried out a crash report."""
    builder = next(u for u in used if u[0] == "com.mojang.datafixers.DataFixerBuilder")
    start = [u for u in used[:used.index(builder)] if u[1] == main_thread and u[0].startswith("net.minecraft.") and "$" not in u[0]][-1]
    end = next(i for i, c in enumerate(loaded) if c[0].startswith("oshi."))
    jar = {c[0] for c in loaded if c[2].endswith(".jar")}
    events = [(i, c[0], False) for i, c in enumerate(loaded[start[2]:end], start[2]) if c[1] == main_thread]
    events += [(at, name, True) for name, thread, at in used if start[2] <= at < end and thread == main_thread]
    result = {}
    for _, name, use in sorted(events, key=lambda e: e[0]):
        if name in jar and name.startswith(LIBRARIES) and not names.get(name, name).startswith(FIXER_ONLY):
            result[name] = result.get(name, False) or use
    return result, start[0], loaded[start[2]:end]


def library_step(loaded, used, main_thread):
    """What the main thread loaded and first used while it loaded the libraries for graphics and sound."""
    order = [c[0] for c in loaded]
    if LIBRARY_LOADER not in order:
        return {}
    start, end = order.index(LIBRARY_LOADER), order.index(AFTER_LIBRARIES)
    result = {name: False for name, thread, source, _ in loaded[start:end]
              if thread == main_thread and source.endswith(".jar") and name.startswith((*LIBRARIES, "io.netty."))}
    for name, thread, at in used:
        if name in result and thread == main_thread and at <= end and not name.startswith(LOADER_ONLY):
            result[name] = True
    return result


def write(folder, file, classes):
    with open(f"{folder}/{file}", "w", encoding="utf-8", newline="\n") as f:
        f.writelines(f"{'use' if use else 'load'} {name}\n" for name, use in classes.items())


def main():
    loaded, used = read(sys.argv[1])
    by_name = {}
    for c in loaded:
        by_name.setdefault(c[0], c)
    begin = next(i for i, c in enumerate(loaded) if c[0] == "net.minecraft.client.main.Main")
    main_thread = loaded[begin][1]
    names = readable_names(sys.argv[3]) if len(sys.argv) > 3 else {}
    first, fixer, window = shared(loaded, used, main_thread, names)
    skip = {c[0] for c in window if c[1] == main_thread} | {fixer} | set(first)
    ahead = [c[0] for c in loaded[begin + 1:] if c[0].startswith(GAME) and c[2].endswith(".jar") and c[0] not in skip
             and (c[1] == main_thread or not names.get(c[0], c[0]).startswith(FIXER_ONLY))]
    lines, number = [], {}

    def add(name):
        if name in number or name not in by_name or not name.startswith(GAME):
            return
        parents = [p for p in by_name[name][3] if p.startswith(GAME)]
        for p in parents:
            add(p)
        number[name] = len(lines)
        lines.append(" ".join([name, *(str(number[p]) for p in parents if p in number)]))

    for name in ahead:
        add(name)
    folder = sys.argv[2]
    write(folder, "start-shared.txt", first)
    libraries = library_step(loaded, used, main_thread)
    if libraries:
        write(folder, "start-libraries.txt", libraries)
    with open(folder + "/start-ahead.txt", "w", encoding="utf-8", newline="\n") as f:
        f.writelines(line + "\n" for line in lines)
    print(f"data fixer {fixer}: {len(window)} classes, {len(first)} of them shared; library step: {len(libraries)}; {len(lines)} classes to load ahead")


main()
