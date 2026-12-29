package dev.pneumono.client.platform;

import dev.pneumono.client.Modules;
import dev.pneumono.client.early.OnlyTheGame;
import dev.pneumono.client.mixin.DensitiesInChunkAccess;
import dev.pneumono.core.Cover;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.condition.AbovePreliminarySurfaceCondition;
import net.minecraft.world.level.levelgen.material.condition.BiomeCondition;
import net.minecraft.world.level.levelgen.material.condition.HoleCondition;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.condition.NoiseThresholdCondition;
import net.minecraft.world.level.levelgen.material.condition.NotCondition;
import net.minecraft.world.level.levelgen.material.condition.SteepCondition;
import net.minecraft.world.level.levelgen.material.condition.StoneDepthCondition;
import net.minecraft.world.level.levelgen.material.condition.TemperatureCondition;
import net.minecraft.world.level.levelgen.material.condition.VerticalGradientCondition;
import net.minecraft.world.level.levelgen.material.condition.WaterCondition;
import net.minecraft.world.level.levelgen.material.condition.YCondition;
import net.minecraft.world.level.levelgen.material.rule.BandlandsRule;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleSupplier;

/** Reads the game's list of rules for grass, sand, deepslate and so on, and asks only those that matter: see {@link Cover}. */
public final class GroundCover {
	/** Stands for all biomes that no rule asks for. */
	private static final Object OTHER_BIOME = new Object();
	/** A mix of biomes takes a few kilobytes, and there are not many different ones. */
	private static final int MOST_MIXES = 1000;

	/** Where the rules of a dimension are kept. */
	public interface Keeper {
		GroundCover pneumono$cover();

		void pneumono$keep(GroundCover cover);
	}

	private record Noise(ResourceKey<NormalNoise> key, boolean everyBlock) {}

	private final MaterialRule source;
	private final RandomState random;
	private final int lowest, highest;
	private final List<Noise> noises = new ArrayList<>();
	private final List<PositionalRandomFactory> chances = new ArrayList<>();
	private final List<MaterialRule> others = new ArrayList<>();
	private final Set<Object> namedBiomes = new HashSet<>();
	private final Cover.Rule<BlockState> rules;
	private final boolean hasSurface;
	private final Map<Set<Object>, Cover<BlockState>> covers = new ConcurrentHashMap<>();

	private GroundCover(MaterialRule source, RandomState random) {
		this.source = source;
		this.random = random;
		VerticalAnchor.Context heights = random.verticalAnchors();
		lowest = heights.minY();
		highest = heights.maxY();
		rules = read(source);
		hasSurface = Cover.hasSurface(rules);
	}

	/** Answers what all the rules would, null if the game has to ask them itself. */
	public static RuleEvaluator of(MaterialRule rules, MaterialRuleContext context, RandomState random, Set<Holder<Biome>> biomes) {
		if (!Modules.FAST_WORLD_LOAD.on() || !OnlyTheGame.MAKES_LAND || biomes == null) return null;
		Keeper keeper = (Keeper) random.materialSystem();
		GroundCover cover = keeper.pneumono$cover();
		if (cover == null || cover.source != rules) keeper.pneumono$keep(cover = new GroundCover(rules, random));
		return cover.new Rock(context, cover.of(biomes));
	}

	private Cover<BlockState> of(Set<Holder<Biome>> biomes) {
		Set<Object> mix = new HashSet<>();
		for (Holder<Biome> biome : biomes) mix.add(namedBiomes.contains(biome) ? biome : OTHER_BIOME);
		if (covers.size() > MOST_MIXES) covers.clear();
		return covers.computeIfAbsent(mix, some -> new Cover<>(rules, some, lowest, highest));
	}

	private Cover.Rule<BlockState> read(MaterialRule rule) {
		return switch (rule) {
			case MaterialRule.HolderHolder(Holder<MaterialRule> named) -> read(named.value());
			case SequenceRule(List<MaterialRule> all) -> Cover.first(all.stream().map(this::read).toList());
			case ConditionRule(MaterialCondition check, MaterialRule then) -> Cover.when(read(check), read(then));
			case BlockRule(BlockState block) -> Cover.block(block);
			case OreVeinRule vein -> {
				BitSet heights = Ground.aboveZero(vein.density(), random, lowest, highest);
				yield Cover.other(number(others, rule), false, y -> heights.get(y - lowest));
			}
			default -> Cover.other(number(others, rule), rule instanceof BandlandsRule, y -> true);
		};
	}

	private Cover.Check read(MaterialCondition check) {
		return switch (check) {
			case MaterialCondition.HolderHolder(Holder<MaterialCondition> named) -> read(named.value());
			case NotCondition(MaterialCondition other) -> Cover.not(read(other));
			case BiomeCondition(HolderSet<Biome> biomes) -> {
				Set<Object> some = new HashSet<>(biomes.stream().toList());
				namedBiomes.addAll(some);
				yield Cover.inBiome(some);
			}
			case NoiseThresholdCondition(ResourceKey<NormalNoise> noise, double from, double to, boolean everyBlock) -> Cover.noise(number(noises, new Noise(noise, everyBlock)), from, to);
			case VerticalGradientCondition fading -> Cover.fading(number(chances, random.getOrCreateRandomFactory(fading.randomName())), height(fading.trueAtAndBelow()), height(fading.falseAtAndAbove()));
			case YCondition(VerticalAnchor from, int perDepth, boolean plusAbove) -> Cover.high(height(from), perDepth, plusAbove);
			case WaterCondition(int offset, int perDepth, boolean plusAbove) -> Cover.outOfWater(offset, perDepth, plusAbove);
			case StoneDepthCondition(int offset, boolean plusDepth, int extraDepth, CaveSurface side) -> Cover.close(offset, plusDepth, extraDepth, side == CaveSurface.CEILING);
			case AbovePreliminarySurfaceCondition ignored -> Cover.NEAR_SURFACE;
			case HoleCondition ignored -> Cover.BARE;
			case SteepCondition ignored -> Cover.STEEP;
			case TemperatureCondition ignored -> Cover.COLD;
			default -> throw new IllegalArgumentException("Unknown: " + check);
		};
	}

	private int height(VerticalAnchor anchor) {
		return anchor.resolveY(random.verticalAnchors());
	}

	private static <T> int number(List<T> all, T one) {
		int known = all.indexOf(one);
		if (known >= 0) return known;
		all.add(one);
		return all.size() - 1;
	}

	/** The rock of one chunk. The game goes through it column by column, from the top. */
	private final class Rock extends Cover.Rock<BlockState> implements RuleEvaluator {
		private final MaterialRuleContext context;
		private final Cover<BlockState> cover;
		private final DoubleSupplier[] noiseHere = new DoubleSupplier[noises.size()];
		private final RuleEvaluator[] otherHere = new RuleEvaluator[others.size()];
		private int x, z;
		private boolean started;

		Rock(MaterialRuleContext context, Cover<BlockState> cover) {
			this.context = context;
			this.cover = cover;
			// Not later: in the middle of a column the game's numbers for the gaps in the ore start with a wrong one
			for (int n = 0; n < otherHere.length; n++) otherHere[n] = other(others.get(n));
		}

		@Override
		public BlockState tryApply(int x, int y, int z) {
			if (!started || x != this.x || z != this.z) {
				started = true;
				this.x = x;
				this.z = z;
				depth = context.surfaceDepth();
				surface = hasSurface ? context.getMinSurfaceLevel() : Integer.MIN_VALUE;
				cover.start(this);
			}
			this.y = y;
			above = context.stoneDepthAbove();
			below = context.stoneDepthBelow();
			water = context.waterHeight();
			return cover.ask(this);
		}

		@Override
		protected double noise(int number) {
			DoubleSupplier noise = noiseHere[number];
			if (noise == null) noise = noiseHere[number] = context.getNoiseSampler(noises.get(number).key, noises.get(number).everyBlock);
			return noise.getAsDouble();
		}

		@Override
		protected double extraDepth() {
			return context.getSurfaceSecondary();
		}

		@Override
		protected double chance(int number) {
			return chances.get(number).at(x, y, z).nextFloat();
		}

		@Override
		protected Object biome() {
			return context.getBiome();
		}

		@Override
		protected boolean isSteep() {
			return context.surfaceGradientX() <= -4 || context.surfaceGradientZ() >= 4;
		}

		@Override
		protected boolean isCold() {
			return context.getBiome().value().coldEnoughToSnow(context.blockPos(), context.getSeaLevel());
		}

		@Override
		protected BlockState other(int number) {
			return otherHere[number].tryApply(x, y, z);
		}

		private RuleEvaluator other(MaterialRule rule) {
			RuleEvaluator all = rule.compile(context);
			if (!(rule instanceof OreVeinRule vein) || !(context.getDensitiesInChunk(vein.density(), true) instanceof DensitiesInChunkAccess numbers)) return all;
			// Most chunks have no vein of ore at all, and the others have it in some layers
			DensityVolume blocks = numbers.pneumono$blocks();
			BitSet layers = new BitSet();
			int size = blocks.size(), height = blocks.sizeY();
			for (int i = 0; i < size; i++) if (!(numbers.pneumono$numbers().get(i) <= 0)) layers.set(i % height);
			int from = blocks.minBlockY();
			return (x, y, z) -> y - from >= height || layers.get(y - from) ? all.tryApply(x, y, z) : null;
		}
	}
}
