package net.wdc.core.world.live;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.api.spatial.WorkstationHits;
import net.wdc.core.world.ingestion.WorkstationIndex;

import java.util.Comparator;

public final class WorkstationSearch {

    private WorkstationSearch() {}

    public static void run(Level level, int cx, int cy, int cz, int radius, String professionId, int limit, WorkstationHits out) {
        WorkstationIndex index = WorkstationIndex.get();
        if (index.size() == 0) return;
        long r2 = (long) radius * radius;
        int minX = cx - radius;
        int maxX = cx + radius;
        int minY = Math.max(cy - radius, level.getMinBuildHeight());
        int maxY = Math.min(cy + radius, level.getMaxBuildHeight() - 1);
        int minZ = cz - radius;
        int maxZ = cz + radius;
        boolean[] full = new boolean[1];
        for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4 && !full[0]; chunkZ++) {
            for (int chunkX = minX >> 4; chunkX <= maxX >> 4 && !full[0]; chunkX++) {
                out.chunksChecked++;
                LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
                if (chunk == null) continue;
                out.chunksLoaded++;
                LevelChunkSection[] sections = chunk.getSections();
                int minSection = chunk.getMinSection();
                int baseX = chunkX << 4;
                int baseZ = chunkZ << 4;
                int lx0 = Math.max(minX - baseX, 0);
                int lx1 = Math.min(maxX - baseX, 15);
                int lz0 = Math.max(minZ - baseZ, 0);
                int lz1 = Math.min(maxZ - baseZ, 15);
                for (int slot = 0; slot < sections.length && !full[0]; slot++) {
                    int baseY = (minSection + slot) << 4;
                    if (baseY + 15 < minY || baseY > maxY) continue;
                    LevelChunkSection section = sections[slot];
                    if (section == null || section.hasOnlyAir()) continue;
                    LiveScan.visit(section, index.matcher(), baseX, baseY, baseZ, lx0, lx1, Math.max(minY - baseY, 0), Math.min(maxY - baseY, 15), lz0, lz1, (x, y, z, id) -> {
                        long dx = x - cx;
                        long dy = y - cy;
                        long dz = z - cz;
                        long d2 = dx * dx + dy * dy + dz * dz;
                        if (d2 > r2) return true;
                        WorkstationIndex.Site site = index.siteOf(id);
                        if (site == null) return true;
                        if (professionId != null && !professionId.equals(site.professionId())) return true;
                        if (out.found.size() >= limit) {
                            out.capped = true;
                            full[0] = true;
                            return false;
                        }
                        out.found.add(new WorkstationHits.Hit(x, y, z, id, site.professionId(), site.poiTypeId(), d2));
                        return true;
                    });
                }
            }
        }
        out.found.sort(Comparator.comparingLong(WorkstationHits.Hit::distanceSq).thenComparingInt(WorkstationHits.Hit::y)
                .thenComparingInt(WorkstationHits.Hit::z).thenComparingInt(WorkstationHits.Hit::x));
    }
}
