package net.wdc.core.world.voxel;

public final class RayMarcher {

    public static final int MISS = 0;
    public static final int STOPPED = 1;
    public static final int UNLOADED = 2;
    public static final int OUT_OF_WORLD = 3;

    public static final int FACE_INSIDE = -1;
    public static final int FACE_NORTH = 0;
    public static final int FACE_SOUTH = 1;
    public static final int FACE_EAST = 2;
    public static final int FACE_WEST = 3;
    public static final int FACE_UP = 4;
    public static final int FACE_DOWN = 5;

    public static final int MAX_COORDINATE = 30_000_000;

    public interface Sink {
        boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit);
    }

    private int ix;
    private int iy;
    private int iz;
    private int sx;
    private int sy;
    private int sz;
    private double tMx;
    private double tMy;
    private double tMz;
    private double tDx;
    private double tDy;
    private double tDz;
    private double tEnter;
    private int face;
    private int voxels;
    private int endX;
    private int endY;
    private int endZ;
    private double endDistance;

    public int voxels() {
        return voxels;
    }

    public int endX() {
        return endX;
    }

    public int endY() {
        return endY;
    }

    public int endZ() {
        return endZ;
    }

    public double endDistance() {
        return endDistance;
    }

    public static void requireFinite(double value, String name) {
        if (Double.isNaN(value) || Double.isInfinite(value)) throw new IllegalArgumentException(name + " must be finite but was " + value);
    }

    public static void requireWorldCoordinate(double value, String name) {
        requireFinite(value, name);
        if (Math.abs(value) > MAX_COORDINATE) throw new IllegalArgumentException(name + " must be within +-" + MAX_COORDINATE + " but was " + value);
    }

    public int march(VoxelSource source, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance, Sink sink) {
        requireWorldCoordinate(ox, "origin x");
        requireWorldCoordinate(oy, "origin y");
        requireWorldCoordinate(oz, "origin z");
        requireFinite(dx, "direction x");
        requireFinite(dy, "direction y");
        requireFinite(dz, "direction z");
        requireFinite(maxDistance, "maxDistance");
        if (maxDistance <= 0.0) throw new IllegalArgumentException("maxDistance must be positive but was " + maxDistance);
        double scale = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        if (scale == 0.0) throw new IllegalArgumentException("direction must not be the zero vector");
        double nx = dx / scale;
        double ny = dy / scale;
        double nz = dz / scale;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= length;
        ny /= length;
        nz /= length;

        voxels = 0;
        ix = (int) Math.floor(ox);
        iy = (int) Math.floor(oy);
        iz = (int) Math.floor(oz);
        sx = nx > 0.0 ? 1 : nx < 0.0 ? -1 : 0;
        sy = ny > 0.0 ? 1 : ny < 0.0 ? -1 : 0;
        sz = nz > 0.0 ? 1 : nz < 0.0 ? -1 : 0;
        tDx = sx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(nx);
        tDy = sy == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(ny);
        tDz = sz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(nz);
        tMx = sx == 0 ? Double.POSITIVE_INFINITY : (sx > 0 ? ix + 1 - ox : ox - ix) * tDx;
        tMy = sy == 0 ? Double.POSITIVE_INFINITY : (sy > 0 ? iy + 1 - oy : oy - iy) * tDy;
        tMz = sz == 0 ? Double.POSITIVE_INFINITY : (sz > 0 ? iz + 1 - oz : oz - iz) * tDz;
        tEnter = 0.0;
        face = FACE_INSIDE;

        int minY = source.minY();
        int maxY = source.maxY();
        while (true) {
            if (tEnter > maxDistance) return finish(MISS);
            if (iy < minY || iy >= maxY) {
                if ((iy < minY && sy <= 0) || (iy >= maxY && sy >= 0)) return finish(OUT_OF_WORLD);
            } else {
                if (!source.isLoaded(ix, iz)) return finish(UNLOADED);
                if (source.airOnly(ix, iy, iz)) {
                    skipSection();
                    continue;
                }
                voxels++;
                double tExit = Math.min(tMx, Math.min(tMy, tMz));
                if (sink.visit(ix, iy, iz, source.stateIdAt(ix, iy, iz), face, tEnter, tExit)) return finish(STOPPED);
            }
            advance();
        }
    }

    private int finish(int status) {
        endX = ix;
        endY = iy;
        endZ = iz;
        endDistance = tEnter;
        return status;
    }

    private void advance() {
        if (tMx <= tMy && tMx <= tMz) {
            ix += sx;
            tEnter = tMx;
            tMx += tDx;
            face = sx > 0 ? FACE_WEST : FACE_EAST;
        } else if (tMy <= tMz) {
            iy += sy;
            tEnter = tMy;
            tMy += tDy;
            face = sy > 0 ? FACE_DOWN : FACE_UP;
        } else {
            iz += sz;
            tEnter = tMz;
            tMz += tDz;
            face = sz > 0 ? FACE_NORTH : FACE_SOUTH;
        }
    }

    private void skipSection() {
        int sectionX = ix >> 4;
        int sectionY = iy >> 4;
        int sectionZ = iz >> 4;
        do {
            advance();
        } while ((ix >> 4) == sectionX && (iy >> 4) == sectionY && (iz >> 4) == sectionZ);
    }
}
