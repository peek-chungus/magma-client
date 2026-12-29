#!/bin/sh
# For Mac and Linux. The same choices as run-benchmark.bat.
set -e
cd "$(dirname "$0")"

pick=$1
if [ -z "$pick" ]; then
	cat <<'TEXT'
This plays Minecraft by itself in several setups and compares them.
Close other programs first, and do not touch the mouse or keyboard while it runs.
The first time, it downloads Minecraft and Java into the "cache" folder here (about 1 GB).

  1  Sodium or Vulkan? Our client both ways, its mods alone, and normal Minecraft, 1.21.11 (3 worlds)
  2  Minecraft 26.4.1, every setup (3 worlds)
  3  Minecraft 1.21.11, every setup (3 worlds)
  4  Everything (5 worlds, takes hours)
  5  Our client against Fabulously Optimized and normal Minecraft, both versions (3 worlds)
  6  Long play: does it stay smooth for hours? Our client and normal Minecraft, both versions (about 3 hours)
  7  Compare install packs like in real play (the .zip files in the "packs" folder)

TEXT
	printf 'Type 1, 2, 3, 4, 5, 6 or 7 and press Enter: '
	read -r pick
fi

find_java() {
	find cache/jdk -path '*/bin/java' -type f 2>/dev/null | head -n 1
}
java=$(find_java)
if [ -z "$java" ]; then
	case $(uname -s) in Darwin) system=macos ;; *) system=linux ;; esac
	case $(uname -m) in arm64 | aarch64) arch=aarch64 ;; *) arch=x64 ;; esac
	mkdir -p cache/jdk
	echo "Downloading Java from Microsoft..."
	curl -fL --retry 3 -o cache/jdk.tar.gz "https://aka.ms/download-jdk/microsoft-jdk-25-$system-$arch.tar.gz"
	tar -xzf cache/jdk.tar.gz -C cache/jdk
	rm cache/jdk.tar.gz
	java=$(find_java)
fi

# Keeps a Mac awake during the test.
awake=$(command -v caffeinate || true)
case $pick in
	1) set -- --versions 1.21.11 --setups normal,mods,client,client-vulkanmod --rounds 3 ;;
	2) set -- --versions 26.4.1 --rounds 3 ;;
	3) set -- --versions 1.21.11 --rounds 3 ;;
	4) set -- ;;
	5) set -- --setups normal,client,client-vulkanmod,fabulously-optimized --rounds 3 ;;
	6) set -- --setups normal,client,client-vulkanmod --long-play 15 ;;
	7) set -- --real-play --rounds 3 ;;
	# Used by the automatic checks on GitHub.
	9) set -- --check ;;
	*) echo "Please choose 1, 2, 3, 4, 5, 6 or 7." && exit 1 ;;
esac
${awake:+"$awake" -d} "$java" Bench.java "$@"
