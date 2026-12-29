#!/usr/bin/env python3
"""Writes down for the launcher what the client is made of: catalog.json, and next to it the folder "client" with our own jars.

  make_catalog.py --version 0.1.0 --jar 26.4.1=path/to.jar --jar 1.21.11=path/to.jar --out launcher/target/files

It takes everything from the same places as the packs for Prism, so there is only one list of mods to keep: pack/lock.json.
"""
import argparse
import json
import re
import shutil
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO / "pack"))
import build_pack  # noqa: E402

# How a game can draw, by the mod that does it. The texts are for people who choose between them.
DRAWERS = {
    "vulkanmod": ("vulkan", "Vulkan", "Vulkan is the fastest. Some mods can't run with it, for example Xaero's maps."),
    "sodium": ("sodium", "Sodium", "Sodium runs nearly every mod, for example Xaero's maps. Vulkan is faster."),
}
# "resource_major" in the file version.json inside of Minecraft's own jar.
RESOURCE_FORMATS = {"26.4.1": 104, "1.21.11": 75}
# The client can't do without these.
FIXED = {"pneumono", "fabric-api", "sodium", "vulkanmod"}
# The mods that crash next to VulkanMod. The client has the list too, for players who don't use the launcher.
CLASHES = REPO / "common/src/main/java/dev/pneumono/client/start/VulkanClash.java"


def drawer(pack, entry, own):
    # A mod that is only there for games with shaders doesn't count.
    mod = next(slug for slug in DRAWERS if entry["mods"].get(slug, {}).get("folder", "mods") in ("mods", "no-shader-mod") and slug in entry["mods"])
    name, title, text = DRAWERS[mod]
    clashes = re.findall(r'new Clash\("([^"]+)", "([^"]+)"\)', CLASHES.read_text()) if mod == "vulkanmod" else []
    if mod == "vulkanmod" and not clashes:
        sys.exit(f"Found no mods in {CLASHES}, stopping")
    mods = [{
        "slug": slug,
        "name": mod["name"],
        # "mc26.4-0.9.4-fabric" and "1.18.1+26.4.1-fabric" are only 0.9.4 and 1.18.1 for people.
        "version": re.sub(r"^mc[\d.]+-|[-+].*$", "", mod["version"]),
        "folder": mod.get("folder", "mods"),
        "filename": mod["filename"],
        "url": mod.get("url"),
        "size": mod["size"],
        "sha512": mod["sha512"],
        "fixed": slug in FIXED,
    } for slug, mod in {"pneumono": own, **entry["mods"]}.items()]
    return {
        "id": name,
        "name": title,
        "text": text,
        "loader": entry["fabric_loader"],
        "mods": mods,
        "config": {file.removeprefix("config/"): data.decode() for file, data in build_pack.configs(entry["mods"]).items()},
        "clashes": dict(clashes),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", required=True)
    parser.add_argument("--jar", action="append", required=True, metavar="MINECRAFT=JAR")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    lock = json.loads((REPO / "pack/lock.json").read_text())
    shutil.rmtree(args.out / "client", ignore_errors=True)
    (args.out / "client").mkdir(parents=True)
    games = []
    for minecraft, path in (jar.split("=", 1) for jar in args.jar):
        data, own = build_pack.own_jar(minecraft, args.version, Path(path), "")
        (args.out / "client" / own["filename"]).write_bytes(data)
        own = {**own, "name": "Pneumono Client", "url": None}
        # The pack without anything after the version is the usual one.
        packs = sorted(pack for pack in lock if pack.split("-")[0] == minecraft)
        for pack in packs:
            build_pack.check(pack, lock[pack]["mods"])
        games.append({
            "id": minecraft,
            "resource_format": RESOURCE_FORMATS[minecraft],
            "java_options": f"{build_pack.JAVA_OPTIONS[minecraft]} {build_pack.JAVA_ARCHIVE}",
            "drawers": [drawer(pack, lock[pack], own) for pack in packs],
        })
    (args.out / "catalog.json").write_text(json.dumps({"games": games}, indent="\t") + "\n")
    for game in games:
        print(game["id"], ", ".join(f"{one['name']} with {len(one['mods'])} files" for one in game["drawers"]))


if __name__ == "__main__":
    main()
