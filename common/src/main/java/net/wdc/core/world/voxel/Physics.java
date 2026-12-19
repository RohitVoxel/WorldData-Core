package net.wdc.core.world.voxel;

import net.wdc.core.api.physics.BlastResult;
import net.wdc.core.api.physics.BuoyancyResult;
import net.wdc.core.api.physics.ColliderBuffer;
import net.wdc.core.api.physics.SupportResult;
import net.wdc.core.world.material.WDCFluidInfo;
import net.wdc.core.world.storage.ClassTables;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class Physics {

    public static final double EPSILON = 1.0E-7;
    public static final double SUPPORT_TOLERANCE = 1.0E-5;
    public static final int BLAST_RAYS = 1352;
    private static final float BLAST_STEP_LOSS = 0.22500001F;
    private static final double BLAST_STEP = 0.30000001192092896;

    public interface PartialShapes {
        boolean live();

        void emit(int x, int y, int z, int stateId, ColliderBuffer out);
    }

    public static final PartialShapes UNRESOLVED = new PartialShapes() {
        @Override
        public boolean live() {
            return false;
        }

        @Override
        public void emit(int x, int y, int z, int stateId, ColliderBuffer out) {
            out.markPartial(x, y, z);
        }
    };

    private Physics() {}

    public static void collect(VoxelSource source, ClassTables tables, PartialShapes partial, double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ, ColliderBuffer out) {
        if (!(minX < maxX && minY < maxY && minZ < maxZ)) throw new IllegalArgumentException("the box must have a positive size on every axis");
        out.begin(minX, minY, minZ, maxX, maxY, maxZ);
        int ix0 = floor(minX - EPSILON);
        int ix1 = floor(maxX + EPSILON);
        int iy0 = floor(minY - EPSILON);
        int iy1 = floor(maxY + EPSILON);
        int iz0 = floor(minZ - EPSILON);
        int iz1 = floor(maxZ + EPSILON);
        int worldMin = source.minY();
        int worldMax = source.maxY() - 1;
        int y0 = Math.max(iy0 - 1, worldMin);
        int y1 = Math.min(iy1 + 1, worldMax);
        for (int y = y0; y <= y1; y++) {
            int my = y < iy0 || y > iy1 ? 1 : 0;
            for (int z = iz0 - 1; z <= iz1 + 1; z++) {
                int mz = z < iz0 || z > iz1 ? 1 : 0;
                for (int x = ix0 - 1; x <= ix1 + 1; x++) {
                    int margin = my + mz + (x < ix0 || x > ix1 ? 1 : 0);
                    if (margin == 3) continue;
                    int id = source.stateIdAt(x, y, z);
                    out.cellsRead++;
                    if (id == VoxelSource.NULL_STATE) {
                        out.unloadedCells++;
                        continue;
                    }
                    int shape = tables.shape(id);
                    int cls = shape & ClassTables.SHAPE_MASK;
                    if (cls == ClassTables.SHAPE_EMPTY) continue;
                    if (margin == 1 && cls != ClassTables.SHAPE_DYNAMIC && (shape & ClassTables.SHAPE_LARGE) == 0) continue;
                    if (margin == 2 && cls != ClassTables.SHAPE_DYNAMIC) continue;
                    if (cls == ClassTables.SHAPE_FULL_CUBE) {
                        if (!out.offer(x, y, z, x + 1.0, y + 1.0, z + 1.0, id)) return;
                    } else {
                        partial.emit(x, y, z, id, out);
                        if (out.capped) return;
                    }
                }
            }
        }
    }

    private static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static int ceil(double value) {
        int i = (int) value;
        return value > i ? i + 1 : i;
    }

    public static void buoyancy(VoxelSource source, GlobalBlockStateRegistry registry, double minX, double minY, double minZ,
                                double maxX, double maxY, double maxZ, BuoyancyResult out) {
        if (!(minX < maxX && minY < maxY && minZ < maxZ)) throw new IllegalArgumentException("the box must have a positive size on every axis");
        out.reset();
        double volume = (maxX - minX) * (maxY - minY) * (maxZ - minZ);
        int x0 = floor(minX);
        int x1 = ceil(maxX) - 1;
        int y0 = Math.max(floor(minY), source.minY());
        int y1 = Math.min(ceil(maxY) - 1, source.maxY() - 1);
        int z0 = floor(minZ);
        int z1 = ceil(maxZ) - 1;
        double water = 0.0;
        double lava = 0.0;
        double other = 0.0;
        for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
                double dz = Math.min(maxZ, z + 1.0) - Math.max(minZ, z);
                if (dz <= 0.0) continue;
                for (int x = x0; x <= x1; x++) {
                    double dx = Math.min(maxX, x + 1.0) - Math.max(minX, x);
                    if (dx <= 0.0) continue;
                    int id = source.stateIdAt(x, y, z);
                    out.cellsRead++;
                    if (id == VoxelSource.NULL_STATE) {
                        out.unloadedCells++;
                        continue;
                    }
                    WDCFluidInfo info = registry.fluidInfoOf(id);
                    if (!info.present()) continue;
                    double height = fluidHeight(source, registry, info, x, y, z);
                    double top = y + height;
                    double depth = top - minY;
                    double dy = Math.min(maxY, top) - Math.max(minY, y);
                    if (dy <= 0.0 && depth <= 0.0) continue;
                    out.fluidCells++;
                    double part = dy > 0.0 ? dx * dz * dy : 0.0;
                    switch (info.kind()) {
                        case WATER -> {
                            water += part;
                            out.hasWater = true;
                            if (Double.isNaN(out.waterSurfaceY) || top > out.waterSurfaceY) out.waterSurfaceY = top;
                            if (depth > out.waterDepth) out.waterDepth = depth;
                        }
                        case LAVA -> {
                            lava += part;
                            out.hasLava = true;
                            if (Double.isNaN(out.lavaSurfaceY) || top > out.lavaSurfaceY) out.lavaSurfaceY = top;
                            if (depth > out.lavaDepth) out.lavaDepth = depth;
                        }
                        default -> {
                            other += part;
                            out.hasOtherFluid = true;
                            if (Double.isNaN(out.otherSurfaceY) || top > out.otherSurfaceY) out.otherSurfaceY = top;
                            if (depth > out.otherDepth) out.otherDepth = depth;
                        }
                    }
                }
            }
        }
        out.waterRatio = Math.min(1.0, water / volume);
        out.lavaRatio = Math.min(1.0, lava / volume);
        out.otherRatio = Math.min(1.0, other / volume);
        out.submergedRatio = Math.min(1.0, (water + lava + other) / volume);
    }

    public static double fluidHeight(VoxelSource source, GlobalBlockStateRegistry registry, WDCFluidInfo info, int x, int y, int z) {
        if (y + 1 < source.maxY()) {
            int above = source.stateIdAt(x, y + 1, z);
            if (above != VoxelSource.NULL_STATE) {
                WDCFluidInfo up = registry.fluidInfoOf(above);
                if (up.present() && up.kind() == info.kind()) return 1.0;
            }
        }
        return Math.max(0, Math.min(8, info.amount())) / 9.0F;
    }

    public static void groundSupport(VoxelSource source, ClassTables tables, PartialShapes partial, ColliderBuffer scratch,
                                     double minX, double minZ, double maxX, double maxZ, double footY, double maxDrop, SupportResult out) {
        if (!(minX < maxX && minZ < maxZ)) throw new IllegalArgumentException("the footprint must have a positive size on both axes");
        if (maxDrop < 0.0) throw new IllegalArgumentException("maxDrop must not be negative but was " + maxDrop);
        out.reset();
        double low = footY - maxDrop;
        collect(source, tables, partial, minX, low, minZ, maxX, footY + EPSILON, maxZ, scratch);
        out.unloadedCells = scratch.unloadedCells;
        out.uncertain = scratch.partialUnresolved || scratch.capped;
        double best = Double.NEGATIVE_INFINITY;
        int n = scratch.count();
        for (int i = 0; i < n; i++) {
            if (!overlaps(scratch, i, minX, minZ, maxX, maxZ)) continue;
            double top = scratch.maxY(i);
            if (top > footY + SUPPORT_TOLERANCE) continue;
            if (top > best) best = top;
        }
        if (best == Double.NEGATIVE_INFINITY) return;
        out.found = true;
        out.supportY = best;
        out.drop = footY - best;
        double area = (maxX - minX) * (maxZ - minZ);
        double[] xs = new double[2 * n + 2];
        double[] zs = new double[2 * n + 2];
        int xc = 0;
        int zc = 0;
        xs[xc++] = minX;
        xs[xc++] = maxX;
        zs[zc++] = minZ;
        zs[zc++] = maxZ;
        double posX = 0.0;
        double negX = 0.0;
        double posZ = 0.0;
        double negZ = 0.0;
        int bestBox = -1;
        double bestArea = -1.0;
        int[] members = new int[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            if (!overlaps(scratch, i, minX, minZ, maxX, maxZ)) continue;
            if (Math.abs(scratch.maxY(i) - best) > SUPPORT_TOLERANCE) continue;
            members[m++] = i;
            double x1 = Math.max(minX, scratch.minX(i));
            double x2 = Math.min(maxX, scratch.maxX(i));
            double z1 = Math.max(minZ, scratch.minZ(i));
            double z2 = Math.min(maxZ, scratch.maxZ(i));
            xs[xc++] = x1;
            xs[xc++] = x2;
            zs[zc++] = z1;
            zs[zc++] = z2;
            double part = (x2 - x1) * (z2 - z1);
            if (part > bestArea) {
                bestArea = part;
                bestBox = i;
            }
            posX = Math.max(posX, scratch.maxX(i) - minX);
            negX = Math.max(negX, maxX - scratch.minX(i));
            posZ = Math.max(posZ, scratch.maxZ(i) - minZ);
            negZ = Math.max(negZ, maxZ - scratch.minZ(i));
        }
        java.util.Arrays.sort(xs, 0, xc);
        java.util.Arrays.sort(zs, 0, zc);
        double covered = 0.0;
        for (int a = 0; a + 1 < xc; a++) {
            double cx1 = xs[a];
            double cx2 = xs[a + 1];
            if (cx2 <= cx1) continue;
            for (int b = 0; b + 1 < zc; b++) {
                double cz1 = zs[b];
                double cz2 = zs[b + 1];
                if (cz2 <= cz1) continue;
                for (int k = 0; k < m; k++) {
                    int i = members[k];
                    if (scratch.minX(i) <= cx1 && scratch.maxX(i) >= cx2 && scratch.minZ(i) <= cz1 && scratch.maxZ(i) >= cz2) {
                        covered += (cx2 - cx1) * (cz2 - cz1);
                        break;
                    }
                }
            }
        }
        out.coverage = Math.min(1.0, covered / area);
        out.slidePosX = posX;
        out.slideNegX = negX;
        out.slidePosZ = posZ;
        out.slideNegZ = negZ;
        out.supportStateId = scratch.stateId(bestBox);
        out.supportClass = tables.support(out.supportStateId);
    }

    private static boolean overlaps(ColliderBuffer b, int i, double minX, double minZ, double maxX, double maxZ) {
        return b.minX(i) < maxX && b.maxX(i) > minX && b.minZ(i) < maxZ && b.maxZ(i) > minZ;
    }

    public static void blast(VoxelSource source, ClassTables tables, double ox, double oy, double oz, double radius, double power,
                             double strengthFactor, BlastResult out) {
        if (!(radius > 0.0)) throw new IllegalArgumentException("radius must be positive but was " + radius);
        if (!(power > 0.0)) throw new IllegalArgumentException("power must be positive but was " + power);
        if (!(strengthFactor > 0.0)) throw new IllegalArgumentException("strengthFactor must be positive but was " + strengthFactor);
        out.reset();
        int minY = source.minY();
        int maxY = source.maxY();
        double radiusSq = radius * radius;
        for (int j = 0; j < 16; j++) {
            for (int k = 0; k < 16; k++) {
                for (int l = 0; l < 16; l++) {
                    if (j != 0 && j != 15 && k != 0 && k != 15 && l != 0 && l != 15) continue;
                    double dx = j / 15.0F * 2.0F - 1.0F;
                    double dy = k / 15.0F * 2.0F - 1.0F;
                    double dz = l / 15.0F * 2.0F - 1.0F;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= len;
                    dy /= len;
                    dz /= len;
                    out.rays++;
                    float strength = (float) (power * strengthFactor);
                    double cx = ox;
                    double cy = oy;
                    double cz = oz;
                    boolean ended = false;
                    for (; strength > 0.0F; strength -= BLAST_STEP_LOSS) {
                        double ddx = cx - ox;
                        double ddy = cy - oy;
                        double ddz = cz - oz;
                        double distSq = ddx * ddx + ddy * ddy + ddz * ddz;
                        if (distSq > radiusSq) {
                            out.raysEscaped++;
                            ended = true;
                            break;
                        }
                        int bx = floor(cx);
                        int by = floor(cy);
                        int bz = floor(cz);
                        if (by < minY || by >= maxY) {
                            ended = true;
                            break;
                        }
                        int id = source.stateIdAt(bx, by, bz);
                        if (id == VoxelSource.NULL_STATE) {
                            out.unloadedRays++;
                            ended = true;
                            break;
                        }
                        out.steps++;
                        double reach = Math.sqrt(distSq);
                        if (reach > out.maxReach) out.maxReach = reach;
                        float resistance = tables.blast(id);
                        if (resistance >= 0.0F) strength -= (resistance + 0.3F) * 0.3F;
                        if (strength > 0.0F && resistance >= 0.0F) out.hit(bx, by, bz);
                        cx += dx * BLAST_STEP;
                        cy += dy * BLAST_STEP;
                        cz += dz * BLAST_STEP;
                    }
                    if (!ended) out.raysAbsorbed++;
                }
            }
        }
    }
}
