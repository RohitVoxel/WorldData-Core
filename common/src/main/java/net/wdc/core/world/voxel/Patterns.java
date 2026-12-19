package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.AuraFalloff;
import net.wdc.core.api.spatial.AuraResult;
import net.wdc.core.api.spatial.CuboidReport;
import net.wdc.core.api.spatial.ImmovableReport;
import net.wdc.core.api.spatial.ScanStep;
import net.wdc.core.api.spatial.StateVisitor;
import net.wdc.core.api.spatial.SymmetryMode;
import net.wdc.core.api.spatial.SymmetryResult;
import net.wdc.core.api.spatial.TemplateVisitor;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

public final class Patterns {

    private Patterns() {}

    public static void matchTemplate(VoxelSource source, int sizeX, int sizeY, int sizeZ, StateTest[] cells, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                     int orientation, int maxMatches, TemplateVisitor visitor, ScanStep out) {
        if (source == null || cells == null || out == null) throw new IllegalArgumentException("source, cells and out must not be null");
        if (cells.length != sizeX * sizeY * sizeZ) throw new IllegalArgumentException("cells must hold sizeX * sizeY * sizeZ entries");
        int anchor = -1;
        int required = 0;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null) continue;
            if (anchor < 0) anchor = i;
            required++;
        }
        int[] order = new int[Math.max(0, required - 1)];
        int n = 0;
        for (int i = 0; i < cells.length; i++) if (cells[i] != null && i != anchor) order[n++] = i;
        int ax = anchor < 0 ? 0 : anchor % sizeX;
        int az = anchor < 0 ? 0 : anchor / sizeX % sizeZ;
        int ay = anchor < 0 ? 0 : anchor / (sizeX * sizeZ);
        int worldMin = source.minY();
        int worldMax = source.maxY();
        int lowY = Math.max(minY, worldMin);
        int highY = Math.min(maxY, worldMax - sizeY);
        for (int oy = lowY; oy <= highY; oy++) {
            for (int oz = minZ; oz <= maxZ; oz++) {
                int ox = minX;
                while (ox <= maxX) {
                    int anchorX = ox + ax;
                    int runEnd = Math.min(maxX, ox + ((anchorX | 15) - anchorX));
                    if (anchor >= 0) {
                        if (!source.isLoaded(anchorX, oz + az)) {
                            out.unloadedCells += runEnd - ox + 1;
                            ox = runEnd + 1;
                            continue;
                        }
                        if (!source.mayContain(anchorX, oy + ay, oz + az, cells[anchor])) {
                            ox = runEnd + 1;
                            continue;
                        }
                    }
                    for (int x = ox; x <= runEnd; x++) {
                        if (!fits(source, cells, sizeX, sizeZ, anchor, ax, ay, az, order, x, oy, oz, out)) continue;
                        out.matches++;
                        if (visitor != null && !visitor.visit(x, oy, oz, orientation)) {
                            out.stopped = true;
                            return;
                        }
                        if (out.matches >= maxMatches) {
                            out.budgetReached = true;
                            return;
                        }
                    }
                    ox = runEnd + 1;
                }
            }
        }
    }

    private static boolean fits(VoxelSource source, StateTest[] cells, int sizeX, int sizeZ, int anchor, int ax, int ay, int az, int[] order, int ox, int oy, int oz, ScanStep out) {
        if (anchor >= 0) {
            int id = source.stateIdAt(ox + ax, oy + ay, oz + az);
            if (id == VoxelSource.NULL_STATE || !cells[anchor].test(id)) return false;
        }
        int layer = sizeX * sizeZ;
        for (int index : order) {
            int cy = index / layer;
            int rem = index % layer;
            int cz = rem / sizeX;
            int cx = rem % sizeX;
            int id = source.stateIdAt(ox + cx, oy + cy, oz + cz);
            if (id == VoxelSource.NULL_STATE) {
                out.unloadedCells++;
                return false;
            }
            if (!cells[index].test(id)) return false;
        }
        return true;
    }

    public static void aura(VoxelSource source, int cx, int cy, int cz, int radius, StateTest[] rules, double[] weights, AuraFalloff falloff, StateTest union, AuraResult out) {
        if (source == null || rules == null || weights == null || falloff == null || union == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        out.reset(rules.length);
        long r2 = (long) radius * radius;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if ((long) dx * dx + (long) dz * dz > r2) continue;
                if (source.isLoaded(cx + dx, cz + dz)) out.loadedColumns++;
                else out.unloadedColumns++;
            }
        }
        int[] memo = new int[64];
        Arrays.fill(memo, -2);
        int lowY = Math.max(cy - radius, source.minY());
        int highY = Math.min(cy + radius, source.maxY() - 1);
        for (int y = lowY; y <= highY; y++) {
            long dy = y - cy;
            for (int z = cz - radius; z <= cz + radius; z++) {
                long dz = z - cz;
                long rem = r2 - dy * dy - dz * dz;
                if (rem < 0L) continue;
                int span = (int) Math.floor(Math.sqrt((double) rem));
                while ((long) span * span > rem) span--;
                while ((long) (span + 1) * (span + 1) <= rem) span++;
                int x = cx - span;
                int hi = cx + span;
                while (x <= hi) {
                    int runEnd = Math.min(hi, x | 15);
                    if (!source.isLoaded(x, z) || !source.mayContain(x, y, z, union)) {
                        x = runEnd + 1;
                        continue;
                    }
                    for (int px = x; px <= runEnd; px++) {
                        int id = source.stateIdAt(px, y, z);
                        if (id < 0) continue;
                        if (id >= memo.length) {
                            int old = memo.length;
                            memo = Arrays.copyOf(memo, Math.max(id + 1, old * 2));
                            Arrays.fill(memo, old, memo.length, -2);
                        }
                        int rule = memo[id];
                        if (rule == -2) {
                            rule = -1;
                            for (int i = 0; i < rules.length; i++) {
                                if (rules[i].test(id)) {
                                    rule = i;
                                    break;
                                }
                            }
                            memo[id] = rule;
                        }
                        if (rule < 0) continue;
                        long ddx = px - cx;
                        long d2 = ddx * ddx + dy * dy + dz * dz;
                        double factor = switch (falloff) {
                            case NONE -> 1.0;
                            case LINEAR -> Math.max(0.0, 1.0 - Math.sqrt((double) d2) / (radius + 1.0));
                            case INVERSE_SQUARE -> 1.0 / (1.0 + d2);
                        };
                        double value = weights[rule] * factor;
                        out.score += value;
                        out.counted++;
                        out.ruleCounts[rule]++;
                        out.ruleScores[rule] += value;
                    }
                    x = runEnd + 1;
                }
            }
        }
    }

    private static boolean sameState(int a, int b, StateTest airLike) {
        if (a == b) return true;
        return airLike != null && airLike.test(a) && airLike.test(b);
    }

    private static void mismatch(SymmetryResult out, int x, int y, int z, int ix, int iy, int iz) {
        if (out.mismatches == 0L) {
            out.firstX = x;
            out.firstY = y;
            out.firstZ = z;
            out.firstImageX = ix;
            out.firstImageY = iy;
            out.firstImageZ = iz;
        }
        out.mismatches++;
    }

    public static void symmetry(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, SymmetryMode mode, StateTest airLike, SymmetryResult out) {
        if (source == null || mode == null || out == null) throw new IllegalArgumentException("source, mode and out must not be null");
        out.reset();
        int sizeX = maxX - minX + 1;
        int sizeZ = maxZ - minZ + 1;
        if (mode == SymmetryMode.ROTATE_90 && sizeX != sizeZ) throw new IllegalArgumentException("ROTATE_90 needs a square footprint but the box is " + sizeX + "x" + sizeZ);
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    int ix;
                    int iy = y;
                    int iz = z;
                    switch (mode) {
                        case MIRROR_X -> {
                            ix = minX + maxX - x;
                            if (ix <= x) continue;
                        }
                        case MIRROR_Y -> {
                            ix = x;
                            iy = minY + maxY - y;
                            if (iy <= y) continue;
                        }
                        case MIRROR_Z -> {
                            ix = x;
                            iz = minZ + maxZ - z;
                            if (iz <= z) continue;
                        }
                        case ROTATE_180 -> {
                            ix = minX + maxX - x;
                            iz = minZ + maxZ - z;
                            long own = (long) (z - minZ) * sizeX + (x - minX);
                            long image = (long) (iz - minZ) * sizeX + (ix - minX);
                            if (image <= own) continue;
                        }
                        default -> {
                            int rx = x - minX;
                            int rz = z - minZ;
                            ix = minX + (sizeZ - 1 - rz);
                            iz = minZ + rx;
                            if (ix == x && iz == z) continue;
                        }
                    }
                    int a = source.stateIdAt(x, y, z);
                    int b = source.stateIdAt(ix, iy, iz);
                    if (a == VoxelSource.NULL_STATE || b == VoxelSource.NULL_STATE) {
                        out.unloadedCells++;
                        continue;
                    }
                    out.compared++;
                    if (!sameState(a, b, airLike)) mismatch(out, x, y, z, ix, iy, iz);
                }
            }
        }
        out.symmetric = out.mismatches == 0L && out.unloadedCells == 0L;
    }

    private static boolean inShell(int x, int y, int z, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int t) {
        return x < minX + t || x > maxX - t || y < minY + t || y > maxY - t || z < minZ + t || z > maxZ - t;
    }

    public static void shell(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, StateTest test, StateVisitor visitor, ScanStep out) {
        if (source == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        if (thickness < 1) throw new IllegalArgumentException("thickness must be at least 1 but was " + thickness);
        out.reset();
        int lowY = Math.max(minY, source.minY());
        int highY = Math.min(maxY, source.maxY() - 1);
        boolean thin = minX + thickness > maxX - thickness;
        for (int y = lowY; y <= highY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean fullRow = thin || y < minY + thickness || y > maxY - thickness || z < minZ + thickness || z > maxZ - thickness;
                int segments = fullRow ? 1 : 2;
                for (int segment = 0; segment < segments; segment++) {
                    int from = fullRow ? minX : (segment == 0 ? minX : maxX - thickness + 1);
                    int to = fullRow ? maxX : (segment == 0 ? minX + thickness - 1 : maxX);
                    for (int x = from; x <= to; x++) {
                        if (!source.isLoaded(x, z)) {
                            out.unloadedCells++;
                            continue;
                        }
                        int id = source.stateIdAt(x, y, z);
                        if (id == VoxelSource.NULL_STATE) {
                            out.unloadedCells++;
                            continue;
                        }
                        out.reads++;
                        if (test != null && !test.test(id)) continue;
                        out.matches++;
                        if (visitor != null && !visitor.visit(x, y, z, id)) {
                            out.stopped = true;
                            return;
                        }
                    }
                }
            }
        }
        out.exhausted = true;
    }

    private static boolean isCorner(int x, int y, int z, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return (x == minX || x == maxX) && (y == minY || y == maxY) && (z == minZ || z == maxZ);
    }

    public static void cuboid(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, StateTest shell, StateTest corner, StateTest interior, CuboidReport out) {
        if (source == null || shell == null || out == null) throw new IllegalArgumentException("source, shell and out must not be null");
        if (thickness < 1) throw new IllegalArgumentException("thickness must be at least 1 but was " + thickness);
        out.reset();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    boolean onShell = inShell(x, y, z, minX, minY, minZ, maxX, maxY, maxZ, thickness);
                    boolean corn = corner != null && isCorner(x, y, z, minX, minY, minZ, maxX, maxY, maxZ);
                    if (!onShell && interior == null) continue;
                    int id = source.stateIdAt(x, y, z);
                    if (id == VoxelSource.NULL_STATE) {
                        out.unloadedCells++;
                        if (out.firstKind == CuboidReport.NONE) note(out, CuboidReport.UNLOADED, x, y, z);
                        continue;
                    }
                    if (corn) {
                        out.cornerCells++;
                        if (!corner.test(id)) {
                            out.cornerMismatches++;
                            if (out.firstKind == CuboidReport.NONE) note(out, CuboidReport.CORNER, x, y, z);
                        }
                    } else if (onShell) {
                        out.shellCells++;
                        if (!shell.test(id)) {
                            out.shellMismatches++;
                            if (out.firstKind == CuboidReport.NONE) note(out, CuboidReport.SHELL, x, y, z);
                        }
                    } else {
                        out.interiorCells++;
                        if (!interior.test(id)) {
                            out.interiorMismatches++;
                            if (out.firstKind == CuboidReport.NONE) note(out, CuboidReport.INTERIOR, x, y, z);
                        }
                    }
                }
            }
        }
        out.valid = out.shellMismatches == 0L && out.cornerMismatches == 0L && out.interiorMismatches == 0L && out.unloadedCells == 0L;
    }

    private static void note(CuboidReport out, int kind, int x, int y, int z) {
        out.firstKind = kind;
        out.firstX = x;
        out.firstY = y;
        out.firstZ = z;
    }

    public static void immovables(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, IntUnaryOperator maskOf, StateTest airLike, ImmovableReport out) {
        if (source == null || maskOf == null || airLike == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        out.reset();
        int lowY = Math.max(minY, source.minY());
        int highY = Math.min(maxY, source.maxY() - 1);
        for (int y = lowY; y <= highY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                int x = minX;
                while (x <= maxX) {
                    int runEnd = Math.min(maxX, x | 15);
                    if (!source.isLoaded(x, z)) {
                        out.unloadedCells += runEnd - x + 1;
                        x = runEnd + 1;
                        continue;
                    }
                    if (source.airOnly(x, y, z)) {
                        x = runEnd + 1;
                        continue;
                    }
                    for (int px = x; px <= runEnd; px++) {
                        int id = source.stateIdAt(px, y, z);
                        if (id == VoxelSource.NULL_STATE) {
                            out.unloadedCells++;
                            continue;
                        }
                        if (airLike.test(id)) continue;
                        out.scanned++;
                        int mask = maskOf.applyAsInt(id);
                        if ((mask & ImmovableReport.UNBREAKABLE) != 0) out.unbreakable++;
                        if ((mask & ImmovableReport.PISTON_BLOCKED) != 0) out.pistonBlocked++;
                        if ((mask & ImmovableReport.BLOCK_ENTITY) != 0) out.blockEntities++;
                        if ((mask & (ImmovableReport.UNBREAKABLE | ImmovableReport.PISTON_BLOCKED)) == 0) out.movable++;
                        else out.list(PosPack.pack(px, y, z), mask);
                    }
                    x = runEnd + 1;
                }
            }
        }
    }
}
