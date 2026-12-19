package net.wdc.core.world.voxel;

import net.wdc.core.api.navigation.NavFlags;
import net.wdc.core.api.navigation.PathClass;
import net.wdc.core.api.navigation.StepResult;
import net.wdc.core.world.storage.ClassTables;

public final class Navigation {

    private Navigation() {}

    private static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    public static int baseClass(VoxelSource source, ClassTables tables, int x, int y, int z) {
        if (y < source.minY() || y >= source.maxY()) return PathClass.UNLOADED;
        int id = source.stateIdAt(x, y, z);
        if (id == VoxelSource.NULL_STATE) return PathClass.UNLOADED;
        int cls = tables.path(id);
        return cls == PathClass.UNKNOWN ? PathClass.BLOCKED : cls;
    }

    public static int withBelow(int base, int below) {
        int type = below != PathClass.WALKABLE && below != PathClass.OPEN && below != PathClass.WATER && below != PathClass.LAVA ? PathClass.WALKABLE : PathClass.OPEN;
        if (below == PathClass.DAMAGE_FIRE) type = PathClass.DAMAGE_FIRE;
        if (below == PathClass.DAMAGE_OTHER) type = PathClass.DAMAGE_OTHER;
        if (below == PathClass.STICKY_HONEY) type = PathClass.STICKY_HONEY;
        if (below == PathClass.POWDER_SNOW) type = PathClass.DANGER_POWDER_SNOW;
        if (below == PathClass.DAMAGE_CAUTIOUS) type = PathClass.DAMAGE_CAUTIOUS;
        return type;
    }

    public static int neighbourVerdict(int neighbour) {
        if (neighbour == PathClass.DAMAGE_OTHER) return PathClass.DANGER_OTHER;
        if (neighbour == PathClass.DAMAGE_FIRE || neighbour == PathClass.LAVA) return PathClass.DANGER_FIRE;
        if (neighbour == PathClass.WATER) return PathClass.WATER_BORDER;
        if (neighbour == PathClass.DAMAGE_CAUTIOUS) return PathClass.DAMAGE_CAUTIOUS;
        return 0;
    }

    public static int staticClass(VoxelSource source, ClassTables tables, int x, int y, int z) {
        int base = baseClass(source, tables, x, y, z);
        if (base == PathClass.UNLOADED) return base;
        int type = base;
        if (type == PathClass.OPEN && y >= source.minY() + 1) {
            int below = baseClass(source, tables, x, y - 1, z);
            if (below == PathClass.UNLOADED) return PathClass.UNLOADED;
            type = withBelow(base, below);
        }
        if (type == PathClass.WALKABLE) {
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    for (int k = -1; k <= 1; k++) {
                        if (i == 0 && k == 0) continue;
                        int verdict = neighbourVerdict(baseClass(source, tables, x + i, y + j, z + k));
                        if (verdict != 0) return verdict;
                    }
                }
            }
        }
        return type;
    }

    public static int applyDoors(int cls, int flags) {
        if (cls == PathClass.DOOR_WOOD_CLOSED && NavFlags.has(flags, NavFlags.OPEN_DOORS) && NavFlags.has(flags, NavFlags.PASS_DOORS)) return PathClass.WALKABLE_DOOR;
        if (cls == PathClass.DOOR_OPEN && !NavFlags.has(flags, NavFlags.PASS_DOORS)) return PathClass.BLOCKED;
        return cls;
    }

    public static int footprint(double size) {
        return floor(size + 1.0F);
    }

    public static long nodeMask(VoxelSource source, ClassTables tables, int x, int y, int z, double mobWidth, double mobHeight, int flags) {
        int w = footprint(mobWidth);
        int h = footprint(mobHeight);
        long mask = 0L;
        for (int dx = 0; dx < w; dx++) {
            for (int dy = 0; dy < h; dy++) {
                for (int dz = 0; dz < w; dz++) {
                    int cls = staticClass(source, tables, x + dx, y + dy, z + dz);
                    if (cls == PathClass.UNLOADED) return PathClass.bit(PathClass.UNLOADED);
                    mask |= PathClass.bit(applyDoors(cls, flags));
                }
            }
        }
        return mask;
    }

    public static int dominant(long mask, int width, boolean originOpen) {
        if ((mask & PathClass.bit(PathClass.UNLOADED)) != 0L) return PathClass.UNLOADED;
        if ((mask & PathClass.bit(PathClass.FENCE)) != 0L) return PathClass.FENCE;
        if ((mask & PathClass.bit(PathClass.UNPASSABLE_RAIL)) != 0L) return PathClass.UNPASSABLE_RAIL;
        int best = PathClass.BLOCKED;
        for (int cls = 0; cls < PathClass.COUNT; cls++) {
            if ((mask & PathClass.bit(cls)) == 0L) continue;
            float malus = PathClass.malus(cls);
            if (malus < 0.0F) return cls;
            if (malus >= PathClass.malus(best)) best = cls;
        }
        if (width <= 1 && best != PathClass.OPEN && PathClass.malus(best) == 0.0F && originOpen) return PathClass.OPEN;
        return best;
    }

    public static int classifyNode(VoxelSource source, ClassTables tables, int x, int y, int z, double mobWidth, double mobHeight, int flags) {
        long mask = nodeMask(source, tables, x, y, z, mobWidth, mobHeight, flags);
        int width = footprint(mobWidth);
        boolean originOpen = width <= 1 && staticClass(source, tables, x, y, z) == PathClass.OPEN;
        return dominant(mask, width, originOpen);
    }

    public static void fillGrid(VoxelSource source, ClassTables tables, int minX, int minY, int minZ, int sx, int sy, int sz, int flags,
                                byte[] out, byte[] scratch) {
        int px = sx + 2;
        int py = sy + 2;
        int pz = sz + 2;
        int worldMin = source.minY();
        int worldMax = source.maxY();
        for (int y = 0; y < py; y++) {
            int wy = minY - 1 + y;
            for (int z = 0; z < pz; z++) {
                for (int x = 0; x < px; x++) {
                    int cls;
                    if (wy < worldMin || wy >= worldMax) cls = PathClass.UNLOADED;
                    else {
                        int id = source.stateIdAt(minX - 1 + x, wy, minZ - 1 + z);
                        if (id == VoxelSource.NULL_STATE) cls = PathClass.UNLOADED;
                        else {
                            cls = tables.path(id);
                            if (cls == PathClass.UNKNOWN) cls = PathClass.BLOCKED;
                        }
                    }
                    scratch[(y * pz + z) * px + x] = (byte) cls;
                }
            }
        }
        for (int y = 0; y < sy; y++) {
            int wy = minY + y;
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    int at = ((y + 1) * pz + (z + 1)) * px + (x + 1);
                    int base = scratch[at];
                    int cls = base;
                    if (base != PathClass.UNLOADED) {
                        if (cls == PathClass.OPEN && wy >= worldMin + 1) {
                            int below = scratch[at - px * pz];
                            cls = below == PathClass.UNLOADED ? PathClass.UNLOADED : withBelow(base, below);
                        }
                        if (cls == PathClass.WALKABLE) {
                            int verdict = 0;
                            scan:
                            for (int j = -1; j <= 1; j++) {
                                for (int k = -1; k <= 1; k++) {
                                    for (int i = -1; i <= 1; i++) {
                                        if (i == 0 && k == 0) continue;
                                        verdict = neighbourVerdict(scratch[at + j * px * pz + k * px + i]);
                                        if (verdict != 0) break scan;
                                    }
                                }
                            }
                            if (verdict != 0) cls = verdict;
                        }
                        if (cls != PathClass.UNLOADED) cls = applyDoors(cls, flags);
                    }
                    out[(y * sz + z) * sx + x] = (byte) cls;
                }
            }
        }
    }

    private static boolean bodyClear(VoxelSource source, ClassTables tables, int x, int y0, int y1, int z, int flags) {
        for (int y = y0; y <= y1; y++) {
            int cls = applyDoors(baseClass(source, tables, x, y, z), flags);
            if (PathClass.blocksBody(cls)) return false;
        }
        return true;
    }

    public static int canStep(VoxelSource source, ClassTables tables, int x1, int y1, int z1, int x2, int y2, int z2, double maxStepUp,
                              double maxDrop, double mobHeight, int flags) {
        int dx = x2 - x1;
        int dz = z2 - z1;
        if (Math.abs(dx) > 1 || Math.abs(dz) > 1 || (dx == 0 && dz == 0)) return StepResult.NOT_ADJACENT;
        int originClass = staticClass(source, tables, x1, y1, z1);
        int destClass = staticClass(source, tables, x2, y2, z2);
        if (originClass == PathClass.UNLOADED || destClass == PathClass.UNLOADED) return StepResult.UNLOADED;
        int dy = y2 - y1;
        if (dy > maxStepUp) return StepResult.TOO_HIGH;
        if (-dy > maxDrop) return StepResult.TOO_DEEP;
        int height = Math.max(1, (int) Math.ceil(mobHeight - 1.0E-9));
        destClass = applyDoors(destClass, flags);
        if (PathClass.blocksBody(destClass)) return StepResult.BLOCKED;
        boolean standable = destClass == PathClass.WALKABLE || destClass == PathClass.WALKABLE_DOOR || destClass == PathClass.WATER_BORDER
                || destClass == PathClass.RAIL || destClass == PathClass.STICKY_HONEY || destClass == PathClass.TRAPDOOR || destClass == PathClass.COCOA
                || PathClass.isHazard(destClass) && destClass != PathClass.LAVA
                || destClass == PathClass.WATER && NavFlags.has(flags, NavFlags.FLOAT);
        if (!standable && destClass != PathClass.LAVA) return StepResult.NO_GROUND;
        int low = Math.min(y1, y2);
        int high = Math.max(y1, y2);
        if (!bodyClear(source, tables, x2, y2 + 1, y2 + height - 1, z2, flags)) return StepResult.BLOCKED;
        if (dy > 0 && !bodyClear(source, tables, x1, y1 + height, y2 + height - 1, z1, flags)) return StepResult.BLOCKED;
        if (dy < 0 && !bodyClear(source, tables, x2, y2 + height, y1 + height - 1, z2, flags)) return StepResult.BLOCKED;
        if (dx != 0 && dz != 0) {
            if (!bodyClear(source, tables, x1, low, high + height - 1, z2, flags) || !bodyClear(source, tables, x2, low, high + height - 1, z1, flags)) return StepResult.BLOCKED;
        }
        if (PathClass.isHazard(destClass)) return StepResult.DANGER;
        return StepResult.OK;
    }
}
