package net.wdc.core.world.voxel;

import net.wdc.core.api.maps.ChunkSliceBuffer;
import net.wdc.core.api.maps.ChunkSurfaceBuffer;
import net.wdc.core.api.maps.ExposedFaceVisitor;
import net.wdc.core.api.maps.GridSize;
import net.wdc.core.api.maps.LineSampleBuffer;
import net.wdc.core.api.maps.SliceAxis;
import net.wdc.core.api.maps.SurfaceOptions;
import net.wdc.core.world.storage.ColumnHeights;

import java.util.Arrays;

public final class Surfaces {

    private static final int[] DX = {0, 0, 1, -1, 0, 0};
    private static final int[] DY = {0, 0, 0, 0, 1, -1};
    private static final int[] DZ = {-1, 1, 0, 0, 0, 0};
    private static final int MAX_FLUID_SCAN = 512;

    private Surfaces() {}

    private static int coverY(VoxelSource source, int x, int z, boolean skipPlants, StateTest plants) {
        int top = source.topY(x, z, ColumnHeights.KIND_SURFACE);
        if (top == VoxelSource.UNKNOWN_HEIGHT) return top;
        if (!skipPlants) return top;
        int minY = source.minY();
        int y = top;
        while (y > minY) {
            int id = source.stateIdAt(x, y, z);
            if (id == VoxelSource.NULL_STATE || !plants.test(id)) break;
            y--;
        }
        return y;
    }

    public static boolean chunkSurface(VoxelSource source, int chunkX, int chunkZ, SurfaceOptions options, StateTest plants, StateTest fluid,
                                       ChunkSurfaceBuffer out) {
        if (source == null || options == null || plants == null || fluid == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        out.reset();
        out.chunkX = chunkX;
        out.chunkZ = chunkZ;
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        if (!source.isLoaded(baseX, baseZ)) return false;
        out.chunkLoaded = true;
        int[] pad = null;
        if (options.includeSlopes) {
            pad = new int[18 * 18];
            for (int pz = 0; pz < 18; pz++) {
                for (int px = 0; px < 18; px++) {
                    int x = baseX + px - 1;
                    int z = baseZ + pz - 1;
                    pad[pz * 18 + px] = source.isLoaded(x, z) ? coverY(source, x, z, options.skipShortPlants, plants) : VoxelSource.UNKNOWN_HEIGHT;
                }
            }
        }
        BiomePalette palette = options.includeBiome ? source.biomes() : null;
        int minY = source.minY();
        int filled = 0;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int index = ChunkSurfaceBuffer.index(lx, lz);
                int x = baseX + lx;
                int z = baseZ + lz;
                int top = pad != null ? pad[(lz + 1) * 18 + lx + 1] : coverY(source, x, z, options.skipShortPlants, plants);
                if (top == VoxelSource.UNKNOWN_HEIGHT) continue;
                filled++;
                int id = source.stateIdAt(x, top, z);
                out.topY[index] = top;
                out.stateId[index] = id;
                if (id != VoxelSource.NULL_STATE && fluid.test(id)) {
                    out.fluidTopY[index] = top;
                    int y = top;
                    int steps = 0;
                    int floorId = VoxelSource.NULL_STATE;
                    while (y > minY && steps++ < MAX_FLUID_SCAN) {
                        y--;
                        int below = source.stateIdAt(x, y, z);
                        if (below == VoxelSource.NULL_STATE || !fluid.test(below)) {
                            floorId = below;
                            break;
                        }
                    }
                    out.floorStateId[index] = floorId;
                    out.depth[index] = top - y;
                }
                if (pad != null) {
                    int here = top;
                    out.slopeNorth[index] = slope(pad[lz * 18 + lx + 1], here);
                    out.slopeSouth[index] = slope(pad[(lz + 2) * 18 + lx + 1], here);
                    out.slopeEast[index] = slope(pad[(lz + 1) * 18 + lx + 2], here);
                    out.slopeWest[index] = slope(pad[(lz + 1) * 18 + lx], here);
                }
                if (palette != null) out.biome[index] = source.biomeAt(x, top, z);
                if (options.includeLight) {
                    int sky = source.skyLight(x, top + 1, z);
                    int block = source.blockLight(x, top + 1, z);
                    out.skyLight[index] = (byte) sky;
                    out.blockLight[index] = (byte) block;
                }
            }
        }
        if (palette != null) {
            String[] ids = new String[palette.size()];
            for (int i = 0; i < ids.length; i++) ids[i] = palette.id(i);
            out.biomeIds = ids;
        }
        out.filledColumns = filled;
        return true;
    }

    private static int slope(int neighbour, int own) {
        return neighbour == VoxelSource.UNKNOWN_HEIGHT ? 0 : neighbour - own;
    }

    public static boolean chunkSlice(VoxelSource source, int chunkX, int chunkZ, int viewY, int maxScanDepth, StateTest solid, ChunkSliceBuffer out) {
        if (source == null || solid == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        if (maxScanDepth < 1) throw new IllegalArgumentException("maxScanDepth must be at least 1 but was " + maxScanDepth);
        out.reset();
        out.chunkX = chunkX;
        out.chunkZ = chunkZ;
        int minY = source.minY();
        int maxY = source.maxY();
        int y = Math.max(minY - 1, Math.min(maxY - 1, viewY));
        int depthLimit = Math.min(maxScanDepth, Math.max(1, maxY - minY));
        out.viewY = y;
        out.maxScanDepth = depthLimit;
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        if (!source.isLoaded(baseX, baseZ)) return false;
        out.chunkLoaded = true;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int index = ChunkSliceBuffer.index(lx, lz);
                int x = baseX + lx;
                int z = baseZ + lz;
                if (y < minY) {
                    out.kind[index] = ChunkSliceBuffer.OPEN_AIR;
                    continue;
                }
                int here = source.stateIdAt(x, y, z);
                int sky = source.skyLight(x, y, z);
                int block = source.blockLight(x, y, z);
                out.light[index] = (byte) (sky < 0 && block < 0 ? -1 : Math.max(sky, block));
                if (here != VoxelSource.NULL_STATE && solid.test(here)) {
                    out.kind[index] = ChunkSliceBuffer.SOLID;
                    continue;
                }
                out.kind[index] = ChunkSliceBuffer.OPEN_AIR;
                for (int d = 1; d <= depthLimit && y - d >= minY; d++) {
                    int below = source.stateIdAt(x, y - d, z);
                    if (below != VoxelSource.NULL_STATE && solid.test(below)) {
                        out.kind[index] = ChunkSliceBuffer.FLOOR_VISIBLE;
                        out.floorStateId[index] = below;
                        out.depth[index] = d;
                        break;
                    }
                }
            }
        }
        return true;
    }

    public static int sliceLength(VoxelSource source, SliceAxis axis) {
        if (axis == SliceAxis.Y) return 256;
        return 16 * (source.maxY() - source.minY());
    }

    public static int sliceStates(VoxelSource source, int chunkX, int chunkZ, SliceAxis axis, int coordinate, int[] out) {
        if (source == null || axis == null || out == null) throw new IllegalArgumentException("source, axis and out must not be null");
        int length = sliceLength(source, axis);
        if (out.length < length) throw new IllegalArgumentException("out must hold at least " + length + " entries but has " + out.length);
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        int minY = source.minY();
        int maxY = source.maxY();
        if (axis == SliceAxis.Y) {
            if (coordinate < minY || coordinate >= maxY) throw new IllegalArgumentException("y must be within " + minY + ".." + (maxY - 1) + " but was " + coordinate);
        } else if (coordinate < 0 || coordinate > 15) {
            throw new IllegalArgumentException("the local " + axis.name().toLowerCase() + " coordinate must be within 0..15 but was " + coordinate);
        }
        if (!source.isLoaded(baseX, baseZ)) return 0;
        if (axis == SliceAxis.Y) {
            for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) out[(lz << 4) | lx] = source.stateIdAt(baseX + lx, coordinate, baseZ + lz);
        } else if (axis == SliceAxis.X) {
            for (int y = minY; y < maxY; y++) for (int lz = 0; lz < 16; lz++) out[((y - minY) << 4) | lz] = source.stateIdAt(baseX + coordinate, y, baseZ + lz);
        } else {
            for (int y = minY; y < maxY; y++) for (int lx = 0; lx < 16; lx++) out[((y - minY) << 4) | lx] = source.stateIdAt(baseX + lx, y, baseZ + coordinate);
        }
        return length;
    }

    public static int gridWidth(int min, int max, int step) {
        if (step < 1) throw new IllegalArgumentException("step must be at least 1 but was " + step);
        if (max < min) throw new IllegalArgumentException("max must not be below min");
        long cells = ((long) max - min) / step + 1L;
        if (cells > Integer.MAX_VALUE) throw new IllegalArgumentException("the grid is too large");
        return (int) cells;
    }

    public static int heightGrid(VoxelSource source, int minX, int minZ, int maxX, int maxZ, int step, int kind, int[] outHeights, int[] outStateIds) {
        if (source == null || outHeights == null) throw new IllegalArgumentException("source and outHeights must not be null");
        int width = gridWidth(minX, maxX, step);
        int depth = gridWidth(minZ, maxZ, step);
        long cells = (long) width * depth;
        if (cells > outHeights.length) throw new IllegalArgumentException("outHeights must hold at least " + cells + " entries but has " + outHeights.length);
        if (outStateIds != null && cells > outStateIds.length) throw new IllegalArgumentException("outStateIds must hold at least " + cells + " entries but has " + outStateIds.length);
        int n = 0;
        for (int j = 0; j < depth; j++) {
            int z = minZ + j * step;
            for (int i = 0; i < width; i++) {
                int x = minX + i * step;
                int top = source.isLoaded(x, z) ? source.topY(x, z, kind) : VoxelSource.UNKNOWN_HEIGHT;
                outHeights[n] = top;
                if (outStateIds != null) outStateIds[n] = top == VoxelSource.UNKNOWN_HEIGHT ? VoxelSource.NULL_STATE : source.stateIdAt(x, top, z);
                n++;
            }
        }
        return n;
    }

    public static int sampleLine(VoxelSource source, int x1, int z1, int x2, int z2, int step, LineSampleBuffer out) {
        if (source == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        int count = LineSampleBuffer.requiredSamples(x1, z1, x2, z2, step);
        if (out.capacity() < count) throw new IllegalArgumentException("out must hold at least " + count + " samples but has " + out.capacity());
        int segments = count - 1;
        for (int i = 0; i < count; i++) {
            int x = segments == 0 ? x1 : i == segments ? x2 : (int) Math.round(x1 + ((double) x2 - x1) * i / segments);
            int z = segments == 0 ? z1 : i == segments ? z2 : (int) Math.round(z1 + ((double) z2 - z1) * i / segments);
            out.x[i] = x;
            out.z[i] = z;
            if (!source.isLoaded(x, z)) {
                out.status[i] = LineSampleBuffer.UNLOADED;
                out.topY[i] = LineSampleBuffer.UNKNOWN;
                out.stateId[i] = VoxelSource.NULL_STATE;
                out.fluidTopY[i] = LineSampleBuffer.UNKNOWN;
                continue;
            }
            out.status[i] = LineSampleBuffer.LOADED;
            int top = source.topY(x, z, ColumnHeights.KIND_SURFACE);
            out.topY[i] = top;
            out.stateId[i] = top == VoxelSource.UNKNOWN_HEIGHT ? VoxelSource.NULL_STATE : source.stateIdAt(x, top, z);
            out.fluidTopY[i] = source.topY(x, z, ColumnHeights.KIND_WATER);
        }
        out.count = count;
        return count;
    }

    public static int visitExposedFaces(VoxelSource source, int chunkX, int chunkZ, StateTest solid, ExposedFaceVisitor visitor) {
        if (source == null || solid == null || visitor == null) throw new IllegalArgumentException("source, solid and visitor must not be null");
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        if (!source.isLoaded(baseX, baseZ)) return 0;
        int minY = source.minY();
        int maxY = source.maxY();
        int visited = 0;
        for (int sectionY = minY >> 4; sectionY <= (maxY - 1) >> 4; sectionY++) {
            int y0 = sectionY << 4;
            if (source.airOnly(baseX, y0, baseZ)) continue;
            if (!source.mayContain(baseX, y0, baseZ, solid)) continue;
            for (int ly = 0; ly < 16; ly++) {
                int y = y0 + ly;
                if (y < minY || y >= maxY) continue;
                for (int lz = 0; lz < 16; lz++) {
                    int z = baseZ + lz;
                    for (int lx = 0; lx < 16; lx++) {
                        int x = baseX + lx;
                        int id = source.stateIdAt(x, y, z);
                        if (id == VoxelSource.NULL_STATE || !solid.test(id)) continue;
                        int mask = 0;
                        for (int face = 0; face < 6; face++) {
                            int nx = x + DX[face];
                            int ny = y + DY[face];
                            int nz = z + DZ[face];
                            boolean exposed;
                            if (ny < minY || ny >= maxY) {
                                exposed = true;
                            } else if (!source.isLoaded(nx, nz)) {
                                exposed = false;
                            } else {
                                int neighbour = source.stateIdAt(nx, ny, nz);
                                exposed = neighbour != VoxelSource.NULL_STATE && !solid.test(neighbour);
                            }
                            if (exposed) mask |= 1 << face;
                        }
                        if (mask == 0) continue;
                        visited++;
                        if (!visitor.visit(x, y, z, id, mask)) return -visited;
                    }
                }
            }
        }
        return visited;
    }

    public static GridSize downsampleVoxels(VoxelSource source, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, int scale, StateTest airLike, int[] out) {
        requireScale(scale);
        if (source == null || airLike == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        if (maxChunkX < minChunkX || maxChunkZ < minChunkZ) throw new IllegalArgumentException("the chunk range is empty");
        int minY = source.minY();
        int height = source.maxY() - minY;
        long sizeX = (long) (maxChunkX - minChunkX + 1) * 16 / scale;
        long sizeZ = (long) (maxChunkZ - minChunkZ + 1) * 16 / scale;
        long sizeY = height / scale;
        long cells = sizeX * sizeY * sizeZ;
        if (cells > out.length) throw new IllegalArgumentException("out must hold at least " + cells + " entries but has " + out.length);
        GridSize size = new GridSize((int) sizeX, (int) sizeY, (int) sizeZ, minChunkX << 4, minY, minChunkZ << 4, scale);
        int air = source.airStateId();
        int[] cell = new int[scale * scale * scale];
        for (int cy = 0; cy < size.sizeY(); cy++) {
            for (int cz = 0; cz < size.sizeZ(); cz++) {
                for (int cx = 0; cx < size.sizeX(); cx++) {
                    int x0 = size.originX() + cx * scale;
                    int y0 = minY + cy * scale;
                    int z0 = size.originZ() + cz * scale;
                    int index = size.index(cx, cy, cz);
                    if (!source.isLoaded(x0, z0)) {
                        out[index] = VoxelSource.NULL_STATE;
                        continue;
                    }
                    if (source.airOnly(x0, y0, z0)) {
                        out[index] = air;
                        continue;
                    }
                    out[index] = dominant(source, x0, y0, z0, scale, air, airLike, cell);
                }
            }
        }
        return size;
    }

    private static int dominant(VoxelSource source, int x0, int y0, int z0, int scale, int air, StateTest airLike, int[] cell) {
        int n = 0;
        for (int y = 0; y < scale; y++) {
            for (int z = 0; z < scale; z++) {
                for (int x = 0; x < scale; x++) {
                    int id = source.stateIdAt(x0 + x, y0 + y, z0 + z);
                    if (id == VoxelSource.NULL_STATE || airLike.test(id)) continue;
                    cell[n++] = id;
                }
            }
        }
        if (n == 0) return air;
        Arrays.sort(cell, 0, n);
        int best = cell[0];
        int bestCount = 0;
        int run = 0;
        for (int i = 0; i < n; i++) {
            run = i > 0 && cell[i] == cell[i - 1] ? run + 1 : 1;
            if (run > bestCount) {
                bestCount = run;
                best = cell[i];
            }
        }
        return best;
    }

    public static GridSize downsampleHeights(VoxelSource source, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, int kind, int scale, int[] out) {
        requireScale(scale);
        if (source == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        if (maxChunkX < minChunkX || maxChunkZ < minChunkZ) throw new IllegalArgumentException("the chunk range is empty");
        long sizeX = (long) (maxChunkX - minChunkX + 1) * 16 / scale;
        long sizeZ = (long) (maxChunkZ - minChunkZ + 1) * 16 / scale;
        long cells = sizeX * sizeZ;
        if (cells > out.length) throw new IllegalArgumentException("out must hold at least " + cells + " entries but has " + out.length);
        GridSize size = new GridSize((int) sizeX, 1, (int) sizeZ, minChunkX << 4, source.minY(), minChunkZ << 4, scale);
        for (int cz = 0; cz < size.sizeZ(); cz++) {
            for (int cx = 0; cx < size.sizeX(); cx++) {
                int best = VoxelSource.UNKNOWN_HEIGHT;
                for (int z = 0; z < scale; z++) {
                    for (int x = 0; x < scale; x++) {
                        int wx = size.originX() + cx * scale + x;
                        int wz = size.originZ() + cz * scale + z;
                        if (!source.isLoaded(wx, wz)) continue;
                        int top = source.topY(wx, wz, kind);
                        if (top != VoxelSource.UNKNOWN_HEIGHT && top > best) best = top;
                    }
                }
                out[cz * size.sizeX() + cx] = best;
            }
        }
        return size;
    }

    private static void requireScale(int scale) {
        if (scale != 2 && scale != 4 && scale != 8) throw new IllegalArgumentException("scale must be 2, 4 or 8 but was " + scale);
    }
}
