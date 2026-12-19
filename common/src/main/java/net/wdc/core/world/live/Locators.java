package net.wdc.core.world.live;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.wdc.core.api.world.LocateResult;
import net.wdc.core.world.voxel.SpreadSearch;
import net.wdc.core.world.work.LocateExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class Locators {

    private Locators() {}

    private record Target(Holder<Structure> structure, StructurePlacement placement) {}

    public static CompletableFuture<LocateResult> structure(net.minecraft.world.level.Level level, String id, int centerX, int centerZ, int radiusChunks) {
        if (!(level instanceof ServerLevel server)) {
            return LocateExecutor.completed(LocateResult.without(LocateResult.Status.UNAVAILABLE_ON_CLIENT, id, 0, "structure data only exists on the server"));
        }
        Registry<Structure> registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> holders = resolveStructures(registry, id);
        if (holders.isEmpty()) return LocateExecutor.completed(LocateResult.without(LocateResult.Status.UNKNOWN_TARGET, id, 0, "no structure matches " + id));
        ChunkGeneratorStructureState state = server.getChunkSource().getGeneratorState();
        state.ensureStructuresGenerated();
        ChunkGenerator generator = server.getChunkSource().getGenerator();
        RandomState random = server.getChunkSource().randomState();
        BiomeSource biomes = generator.getBiomeSource();
        Climate.Sampler sampler = random.sampler();
        List<Target> targets = new ArrayList<>();
        for (Holder<Structure> holder : holders) {
            for (StructurePlacement placement : state.getPlacementsForStructure(holder)) targets.add(new Target(holder, placement));
        }
        if (targets.isEmpty()) return LocateExecutor.completed(LocateResult.without(LocateResult.Status.NOT_FOUND, id, 0, "no placement is configured for " + id));
        long seed = state.getLevelSeed();
        return LocateExecutor.submit(id, cancelled -> searchStructures(server, registry, id, targets, state, generator, random, biomes, sampler, seed, centerX, centerZ, radiusChunks, cancelled));
    }

    private static List<Holder<Structure>> resolveStructures(Registry<Structure> registry, String id) {
        List<Holder<Structure>> out = new ArrayList<>();
        if (id.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(id.substring(1));
            if (tag == null) return out;
            registry.getTag(TagKey.create(Registries.STRUCTURE, tag)).ifPresent(set -> set.forEach(out::add));
            return out;
        }
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null) return out;
        registry.getHolder(ResourceKey.create(Registries.STRUCTURE, location)).ifPresent(out::add);
        return out;
    }

    private static LocateResult searchStructures(ServerLevel level, Registry<Structure> registry, String id, List<Target> targets, ChunkGeneratorStructureState state,
                                                 ChunkGenerator generator, RandomState random, BiomeSource biomes, Climate.Sampler sampler, long seed,
                                                 int centerX, int centerZ, int radiusChunks, BooleanSupplier cancelled) {
        int centerChunkX = centerX >> 4;
        int centerChunkZ = centerZ >> 4;
        double maxDistanceSq = (double) radiusChunks * 16.0 * radiusChunks * 16.0;
        long checked = 0;
        double best = Double.MAX_VALUE;
        int bestX = 0;
        int bestZ = 0;
        Holder<Structure> bestStructure = null;
        for (Target target : targets) {
            if (cancelled.getAsBoolean()) return LocateResult.without(LocateResult.Status.CANCELLED, id, checked, "cancelled");
            Holder<Structure> structure = target.structure();
            if (target.placement() instanceof RandomSpreadStructurePlacement spread) {
                SpreadSearch.Probe probe = (gx, gz, out) -> {
                    ChunkPos potential = spread.getPotentialStructureChunk(seed, gx, gz);
                    if (!spread.isStructureChunk(state, potential.x, potential.z)) return false;
                    if (!validBiome(structure, generator, random, biomes, sampler, level, potential)) return false;
                    long dx = ((long) potential.x - centerChunkX) * 16L;
                    long dz = ((long) potential.z - centerChunkZ) * 16L;
                    out.chunkX = potential.x;
                    out.chunkZ = potential.z;
                    out.distanceSq = (double) (dx * dx + dz * dz);
                    return true;
                };
                SpreadSearch.Outcome outcome = SpreadSearch.find(centerChunkX, centerChunkZ, spread.spacing(), SpreadSearch.ringsFor(radiusChunks, spread.spacing()), maxDistanceSq, probe, cancelled, null);
                checked += outcome.checked;
                if (outcome.cancelled) return LocateResult.without(LocateResult.Status.CANCELLED, id, checked, "cancelled");
                if (outcome.found && outcome.distanceSq < best) {
                    best = outcome.distanceSq;
                    bestX = outcome.chunkX;
                    bestZ = outcome.chunkZ;
                    bestStructure = structure;
                }
            } else if (target.placement() instanceof ConcentricRingsStructurePlacement rings) {
                List<ChunkPos> positions = state.getRingPositionsFor(rings);
                if (positions == null) continue;
                for (ChunkPos pos : positions) {
                    if (cancelled.getAsBoolean()) return LocateResult.without(LocateResult.Status.CANCELLED, id, checked, "cancelled");
                    checked++;
                    long dx = ((long) pos.x - centerChunkX) * 16L;
                    long dz = ((long) pos.z - centerChunkZ) * 16L;
                    double distanceSq = (double) (dx * dx + dz * dz);
                    if (distanceSq > maxDistanceSq || distanceSq >= best) continue;
                    best = distanceSq;
                    bestX = pos.x;
                    bestZ = pos.z;
                    bestStructure = structure;
                }
            }
        }
        if (bestStructure == null) return LocateResult.without(LocateResult.Status.NOT_FOUND, id, checked, "no candidate within " + radiusChunks + " chunks");
        ChunkPos found = new ChunkPos(bestX, bestZ);
        int x = found.getMiddleBlockX();
        int z = found.getMiddleBlockZ();
        ResourceLocation key = registry.getKey(bestStructure.value());
        return new LocateResult(LocateResult.Status.FOUND, id, key == null ? "unknown" : key.toString(), x, 0, z, Math.sqrt(best), false, checked, "placement candidate");
    }

    private static boolean validBiome(Holder<Structure> structure, ChunkGenerator generator, RandomState random, BiomeSource biomes, Climate.Sampler sampler,
                                      ServerLevel level, ChunkPos pos) {
        HolderSet<Biome> allowed = structure.value().biomes();
        int x = pos.getMiddleBlockX();
        int z = pos.getMiddleBlockZ();
        int y = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
        Holder<Biome> biome = biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, sampler);
        return allowed.contains(biome);
    }

    public static CompletableFuture<LocateResult> biome(net.minecraft.world.level.Level level, String id, int centerX, int centerY, int centerZ, int radiusBlocks, int horizontalStep, int verticalStep) {
        if (!(level instanceof ServerLevel server)) {
            return LocateExecutor.completed(LocateResult.without(LocateResult.Status.UNAVAILABLE_ON_CLIENT, id, 0, "biome generation data only exists on the server"));
        }
        Registry<Biome> registry = server.registryAccess().registryOrThrow(Registries.BIOME);
        Predicate<Holder<Biome>> test = biomeTest(registry, id);
        if (test == null) return LocateExecutor.completed(LocateResult.without(LocateResult.Status.UNKNOWN_TARGET, id, 0, "no biome matches " + id));
        ChunkGenerator generator = server.getChunkSource().getGenerator();
        BiomeSource source = generator.getBiomeSource();
        Climate.Sampler sampler = server.getChunkSource().randomState().sampler();
        BlockPos origin = new BlockPos(centerX, centerY, centerZ);
        return LocateExecutor.submit(id, cancelled -> {
            long[] checked = new long[1];
            Predicate<Holder<Biome>> guarded = holder -> {
                if (cancelled.getAsBoolean()) throw new CancellationException("cancelled");
                checked[0]++;
                return test.test(holder);
            };
            Pair<BlockPos, Holder<Biome>> found = source.findClosestBiome3d(origin, radiusBlocks, horizontalStep, verticalStep, guarded, sampler, server);
            if (found == null) return LocateResult.without(LocateResult.Status.NOT_FOUND, id, checked[0], "no match within " + radiusBlocks + " blocks");
            BlockPos at = found.getFirst();
            ResourceLocation key = registry.getKey(found.getSecond().value());
            double dx = at.getX() - centerX;
            double dy = at.getY() - centerY;
            double dz = at.getZ() - centerZ;
            return new LocateResult(LocateResult.Status.FOUND, id, key == null ? "unknown" : key.toString(), at.getX(), at.getY(), at.getZ(),
                    Math.sqrt(dx * dx + dy * dy + dz * dz), true, checked[0], "biome source match");
        });
    }

    private static Predicate<Holder<Biome>> biomeTest(Registry<Biome> registry, String id) {
        if (id.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(id.substring(1));
            if (tag == null) return null;
            TagKey<Biome> key = TagKey.create(Registries.BIOME, tag);
            if (registry.getTag(key).isEmpty()) return null;
            return holder -> holder.is(key);
        }
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || registry.getOptional(location).isEmpty()) return null;
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, location);
        return holder -> holder.is(key);
    }
}
