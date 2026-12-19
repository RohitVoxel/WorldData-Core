package net.wdc.core.api.spatial;

public abstract class ScanShape {

    public static final int MAX_RADIUS = 1024;

    public abstract int minX();

    public abstract int minY();

    public abstract int minZ();

    public abstract int maxX();

    public abstract int maxY();

    public abstract int maxZ();

    public abstract boolean contains(int x, int y, int z);

    public abstract int rowMin(int y, int z);

    public abstract int rowMax(int y, int z);

    static long isqrt(long value) {
        if (value <= 0L) return 0L;
        long root = (long) Math.sqrt((double) value);
        while (root * root > value) root--;
        while ((root + 1) * (root + 1) <= value) root++;
        return root;
    }

    private static void checkRadius(int radius, String name) {
        if (radius < 0 || radius > MAX_RADIUS) throw new IllegalArgumentException(name + " must be within 0.." + MAX_RADIUS + " but was " + radius);
    }

    public static ScanShape box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (maxX < minX || maxY < minY || maxZ < minZ) throw new IllegalArgumentException("the box is empty: min must not exceed max");
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static ScanShape sphere(int cx, int cy, int cz, int radius) {
        checkRadius(radius, "radius");
        return new Sphere(cx, cy, cz, radius);
    }

    public static ScanShape cylinder(int cx, int cz, int minY, int maxY, int radius) {
        checkRadius(radius, "radius");
        if (maxY < minY) throw new IllegalArgumentException("minY must not exceed maxY");
        return new Cylinder(cx, cz, minY, maxY, radius);
    }

    public static ScanShape ellipsoid(int cx, int cy, int cz, int radiusX, int radiusY, int radiusZ) {
        checkRadius(radiusX, "radiusX");
        checkRadius(radiusY, "radiusY");
        checkRadius(radiusZ, "radiusZ");
        if (radiusX < 1 || radiusY < 1 || radiusZ < 1) throw new IllegalArgumentException("ellipsoid radii must be at least 1");
        return new Ellipsoid(cx, cy, cz, radiusX, radiusY, radiusZ);
    }

    public static ScanShape cone(int cx, int cz, int baseY, int height, int baseRadius, boolean pointsUp) {
        checkRadius(baseRadius, "baseRadius");
        if (height < 1 || height > MAX_RADIUS) throw new IllegalArgumentException("height must be within 1.." + MAX_RADIUS + " but was " + height);
        return new Cone(cx, cz, baseY, height, baseRadius, pointsUp);
    }

    private static final class Box extends ScanShape {
        private final int x0, y0, z0, x1, y1, z1;

        Box(int x0, int y0, int z0, int x1, int y1, int z1) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
        }

        public int minX() { return x0; }
        public int minY() { return y0; }
        public int minZ() { return z0; }
        public int maxX() { return x1; }
        public int maxY() { return y1; }
        public int maxZ() { return z1; }

        public boolean contains(int x, int y, int z) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
        }

        public int rowMin(int y, int z) {
            return y < y0 || y > y1 || z < z0 || z > z1 ? 1 : x0;
        }

        public int rowMax(int y, int z) {
            return y < y0 || y > y1 || z < z0 || z > z1 ? 0 : x1;
        }
    }

    private static final class Sphere extends ScanShape {
        private final int cx, cy, cz, r;

        Sphere(int cx, int cy, int cz, int r) {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.r = r;
        }

        public int minX() { return cx - r; }
        public int minY() { return cy - r; }
        public int minZ() { return cz - r; }
        public int maxX() { return cx + r; }
        public int maxY() { return cy + r; }
        public int maxZ() { return cz + r; }

        private long remainder(int y, int z) {
            long dy = y - cy;
            long dz = z - cz;
            return (long) r * r - dy * dy - dz * dz;
        }

        public boolean contains(int x, int y, int z) {
            long dx = x - cx;
            return remainder(y, z) - dx * dx >= 0L;
        }

        public int rowMin(int y, int z) {
            long rem = remainder(y, z);
            return rem < 0L ? 1 : cx - (int) isqrt(rem);
        }

        public int rowMax(int y, int z) {
            long rem = remainder(y, z);
            return rem < 0L ? 0 : cx + (int) isqrt(rem);
        }
    }

    private static final class Cylinder extends ScanShape {
        private final int cx, cz, y0, y1, r;

        Cylinder(int cx, int cz, int y0, int y1, int r) {
            this.cx = cx;
            this.cz = cz;
            this.y0 = y0;
            this.y1 = y1;
            this.r = r;
        }

        public int minX() { return cx - r; }
        public int minY() { return y0; }
        public int minZ() { return cz - r; }
        public int maxX() { return cx + r; }
        public int maxY() { return y1; }
        public int maxZ() { return cz + r; }

        private long remainder(int y, int z) {
            if (y < y0 || y > y1) return -1L;
            long dz = z - cz;
            return (long) r * r - dz * dz;
        }

        public boolean contains(int x, int y, int z) {
            long dx = x - cx;
            return remainder(y, z) - dx * dx >= 0L;
        }

        public int rowMin(int y, int z) {
            long rem = remainder(y, z);
            return rem < 0L ? 1 : cx - (int) isqrt(rem);
        }

        public int rowMax(int y, int z) {
            long rem = remainder(y, z);
            return rem < 0L ? 0 : cx + (int) isqrt(rem);
        }
    }

    private static final class Ellipsoid extends ScanShape {
        private final int cx, cy, cz, rx, ry, rz;
        private final long rx2, ry2, rz2;

        Ellipsoid(int cx, int cy, int cz, int rx, int ry, int rz) {
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            this.rx2 = (long) rx * rx;
            this.ry2 = (long) ry * ry;
            this.rz2 = (long) rz * rz;
        }

        public int minX() { return cx - rx; }
        public int minY() { return cy - ry; }
        public int minZ() { return cz - rz; }
        public int maxX() { return cx + rx; }
        public int maxY() { return cy + ry; }
        public int maxZ() { return cz + rz; }

        private long reach(int y, int z) {
            long dy = y - cy;
            long dz = z - cz;
            long total = rx2 * ry2 * rz2 - dy * dy * rx2 * rz2 - dz * dz * rx2 * ry2;
            if (total < 0L) return -1L;
            return total / (ry2 * rz2);
        }

        public boolean contains(int x, int y, int z) {
            long dx = x - cx;
            long reach = reach(y, z);
            return reach >= 0L && dx * dx <= reach;
        }

        public int rowMin(int y, int z) {
            long reach = reach(y, z);
            return reach < 0L ? 1 : cx - (int) isqrt(reach);
        }

        public int rowMax(int y, int z) {
            long reach = reach(y, z);
            return reach < 0L ? 0 : cx + (int) isqrt(reach);
        }
    }

    private static final class Cone extends ScanShape {
        private final int cx, cz, baseY, h, r;
        private final boolean up;

        Cone(int cx, int cz, int baseY, int h, int r, boolean up) {
            this.cx = cx;
            this.cz = cz;
            this.baseY = baseY;
            this.h = h;
            this.r = r;
            this.up = up;
        }

        public int minX() { return cx - r; }
        public int minY() { return up ? baseY : baseY - h + 1; }
        public int minZ() { return cz - r; }
        public int maxX() { return cx + r; }
        public int maxY() { return up ? baseY + h - 1 : baseY; }
        public int maxZ() { return cz + r; }

        private long reach(int y, int z) {
            int k = up ? y - baseY : baseY - y;
            if (k < 0 || k >= h) return -1L;
            long dz = z - cz;
            long layer = (long) r * (h - k);
            long total = layer * layer - dz * dz * h * h;
            if (total < 0L) return -1L;
            return total / ((long) h * h);
        }

        public boolean contains(int x, int y, int z) {
            long dx = x - cx;
            long reach = reach(y, z);
            return reach >= 0L && dx * dx <= reach;
        }

        public int rowMin(int y, int z) {
            long reach = reach(y, z);
            return reach < 0L ? 1 : cx - (int) isqrt(reach);
        }

        public int rowMax(int y, int z) {
            long reach = reach(y, z);
            return reach < 0L ? 0 : cx + (int) isqrt(reach);
        }
    }
}
