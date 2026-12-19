package net.wdc.core.debug.diagnostics;

import net.wdc.core.api.request.WDCFreshness;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveStates;
import net.wdc.core.world.live.LiveStats;
import net.wdc.core.world.live.LiveVersions;
import net.wdc.core.world.live.PalettedAccess;
import net.wdc.core.world.live.WDCSectionAttachment;
import net.wdc.core.world.live.WDCSectionHolder;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CoreDiagnostics {

    private static final String OPERATION = "diagnostics dumps";

    private final GlobalBlockStateRegistry registry;

    public CoreDiagnostics(GlobalBlockStateRegistry registry) {
        this.registry = registry;
    }

    public WDCDiagnosticsSnapshot snapshot() {
        LiveStats.Snapshot live = LiveStats.snapshot();
        return new WDCDiagnosticsSnapshot(live.chunks(), live.sections(), live.countArrays(), live.countRebuilds(),
                live.estimatedBytes(), registry == null ? 0 : registry.size(), PalettedAccess.isAvailable());
    }

    public Optional<WDCChunkDump> dumpChunk(String dimensionId, int chunkX, int chunkZ) {
        LevelChunk chunk = chunk(dimensionId, chunkX, chunkZ);
        if (chunk == null) return Optional.empty();
        LevelChunkSection[] sections = chunk.getSections();
        List<WDCSectionDump> dumps = new ArrayList<>(sections.length);
        long bytes = 0L;
        for (int slot = 0; slot < sections.length; slot++) {
            WDCSectionDump dump = describe(sections[slot], chunk.getMinSection() + slot);
            bytes += dump.estimatedBytes();
            dumps.add(dump);
        }
        return Optional.of(new WDCChunkDump(dimensionId, chunkX, chunkZ, WDCFreshness.LIVE, LiveVersions.chunkVersion(chunk),
                bytes, false, null, dumps));
    }

    public Optional<WDCSectionDump> dumpSection(String dimensionId, int chunkX, int sectionY, int chunkZ) {
        LevelChunk chunk = chunk(dimensionId, chunkX, chunkZ);
        if (chunk == null) return Optional.empty();
        int slot = sectionY - chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        if (slot < 0 || slot >= sections.length) return Optional.empty();
        return Optional.of(describe(sections[slot], sectionY));
    }

    private LevelChunk chunk(String dimensionId, int chunkX, int chunkZ) {
        if (dimensionId == null || dimensionId.isBlank()) throw new IllegalArgumentException("dimensionId must not be blank");
        return LiveLevels.loadedChunk(OPERATION, dimensionId, chunkX, chunkZ);
    }

    private WDCSectionDump describe(LevelChunkSection section, int sectionY) {
        LiveStates states = LiveStates.get();
        Map<Integer, Integer> tally = new HashMap<>();
        int occupied = 0;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int id = states.idOf(section.getBlockState(x, y, z));
                    tally.merge(id, 1, Integer::sum);
                }
            }
        }
        List<Map.Entry<Integer, Integer>> ordered = new ArrayList<>(tally.entrySet());
        ordered.sort(Map.Entry.<Integer, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey(Comparator.naturalOrder())));
        List<WDCPaletteEntry> palette = new ArrayList<>(ordered.size());
        for (Map.Entry<Integer, Integer> entry : ordered) {
            var key = registry.keyOf(entry.getKey());
            if (!net.wdc.core.world.storage.BlockToken.isAir(registry.tokenOf(entry.getKey()))) occupied += entry.getValue();
            palette.add(new WDCPaletteEntry(entry.getKey(), key.blockId(), key.asString(), entry.getValue()));
        }
        PalettedAccess view = new PalettedAccess();
        int kind = view.refresh(section.getStates());
        long version = -1L;
        long bytes = 0L;
        if (section instanceof WDCSectionHolder holder) {
            WDCSectionAttachment attachment = holder.wdc$attachment();
            if (attachment != null) {
                version = attachment.sectionVersion;
                int[] counts = attachment.countsSnapshot();
                bytes = counts == null ? 0L : 16L + 4L * counts.length;
            }
        }
        return new WDCSectionDump(sectionY, kindName(kind), occupied, view.paletteSize(), version, bytes, List.copyOf(palette));
    }

    private static String kindName(int kind) {
        return switch (kind) {
            case PalettedAccess.KIND_SINGLE -> "SINGLE";
            case PalettedAccess.KIND_INDIRECT -> "INDIRECT";
            case PalettedAccess.KIND_GLOBAL -> "GLOBAL";
            default -> "FALLBACK";
        };
    }
}
