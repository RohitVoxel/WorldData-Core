package net.wdc.core.world.voxel;

import java.util.function.BooleanSupplier;

public final class SpreadSearch {

    public interface Probe {
        boolean probe(int gridChunkX, int gridChunkZ, Candidate out);
    }

    public static final class Candidate {
        public int chunkX;
        public int chunkZ;
        public double distanceSq;
    }

    public static final class Outcome {
        public boolean found;
        public boolean cancelled;
        public int chunkX;
        public int chunkZ;
        public double distanceSq;
        public long checked;
    }

    private SpreadSearch() {}

    public static int ringsFor(int radiusChunks, int spacing) {
        if (spacing < 1) throw new IllegalArgumentException("spacing must be at least 1 but was " + spacing);
        return radiusChunks / spacing + 2;
    }

    public static Outcome find(int centerChunkX, int centerChunkZ, int spacing, int maxRing, double maxDistanceSq, Probe probe, BooleanSupplier cancelled, Outcome out) {
        if (spacing < 1) throw new IllegalArgumentException("spacing must be at least 1 but was " + spacing);
        Outcome result = out == null ? new Outcome() : out;
        result.found = false;
        result.cancelled = false;
        result.checked = 0;
        Candidate candidate = new Candidate();
        for (int ring = 0; ring <= maxRing; ring++) {
            boolean any = false;
            double best = Double.MAX_VALUE;
            int bestX = 0;
            int bestZ = 0;
            for (int dz = -ring; dz <= ring; dz++) {
                boolean zEdge = dz == -ring || dz == ring;
                for (int dx = -ring; dx <= ring; dx++) {
                    if (!zEdge && dx != -ring && dx != ring) continue;
                    if (cancelled.getAsBoolean()) {
                        result.cancelled = true;
                        return result;
                    }
                    result.checked++;
                    if (!probe.probe(centerChunkX + spacing * dx, centerChunkZ + spacing * dz, candidate)) continue;
                    if (candidate.distanceSq > maxDistanceSq) continue;
                    if (candidate.distanceSq < best) {
                        best = candidate.distanceSq;
                        bestX = candidate.chunkX;
                        bestZ = candidate.chunkZ;
                        any = true;
                    }
                }
            }
            if (any) {
                result.found = true;
                result.chunkX = bestX;
                result.chunkZ = bestZ;
                result.distanceSq = best;
                return result;
            }
        }
        return result;
    }
}
