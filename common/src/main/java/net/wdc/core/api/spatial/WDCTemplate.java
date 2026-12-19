package net.wdc.core.api.spatial;

import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.world.voxel.TemplateGrid;

import java.util.Map;

public final class WDCTemplate {

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final BlockMatcher[] cells;

    private WDCTemplate(int sizeX, int sizeY, int sizeZ, BlockMatcher[] cells) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.cells = cells;
    }

    public static Builder builder(int sizeX, int sizeY, int sizeZ) {
        return new Builder(sizeX, sizeY, sizeZ);
    }

    public static WDCTemplate fromLayers(Map<Character, BlockMatcher> legend, String[][] layers) {
        if (legend == null || layers == null || layers.length == 0) throw new IllegalArgumentException("legend and layers must not be empty");
        int sizeY = layers.length;
        int sizeZ = layers[0].length;
        if (sizeZ == 0) throw new IllegalArgumentException("a layer needs at least one row");
        int sizeX = layers[0][0].length();
        Builder builder = new Builder(sizeX, sizeY, sizeZ);
        for (int y = 0; y < sizeY; y++) {
            if (layers[y].length != sizeZ) throw new IllegalArgumentException("layer " + y + " has " + layers[y].length + " rows but layer 0 has " + sizeZ);
            for (int z = 0; z < sizeZ; z++) {
                String row = layers[y][z];
                if (row.length() != sizeX) throw new IllegalArgumentException("row " + z + " of layer " + y + " has " + row.length() + " columns but expected " + sizeX);
                for (int x = 0; x < sizeX; x++) {
                    char symbol = row.charAt(x);
                    if (symbol == ' ' || symbol == '?') continue;
                    BlockMatcher matcher = legend.get(symbol);
                    if (matcher == null) throw new IllegalArgumentException("symbol '" + symbol + "' is not in the legend");
                    builder.set(x, y, z, matcher);
                }
            }
        }
        return builder.build();
    }

    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }

    public long volume() {
        return (long) sizeX * sizeY * sizeZ;
    }

    private int index(int x, int y, int z) {
        return (y * sizeZ + z) * sizeX + x;
    }

    public BlockMatcher matcherAt(int x, int y, int z) {
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) throw new IndexOutOfBoundsException("cell " + x + "," + y + "," + z);
        return cells[index(x, y, z)];
    }

    public int requiredCells() {
        int count = 0;
        for (BlockMatcher cell : cells) if (cell != null) count++;
        return count;
    }

    public WDCTemplate rotatedY(int quarterTurns) {
        int turns = Math.floorMod(quarterTurns, 4);
        WDCTemplate current = this;
        for (int i = 0; i < turns; i++) current = current.rotateOnce();
        return current;
    }

    private WDCTemplate rotateOnce() {
        BlockMatcher[] out = TemplateGrid.rotate(cells, sizeX, sizeY, sizeZ, new BlockMatcher[cells.length]);
        return new WDCTemplate(sizeZ, sizeY, sizeX, out);
    }

    public WDCTemplate mirroredX() {
        BlockMatcher[] out = TemplateGrid.mirror(cells, sizeX, sizeY, sizeZ, new BlockMatcher[cells.length]);
        return new WDCTemplate(sizeX, sizeY, sizeZ, out);
    }

    public boolean sameShapeAs(WDCTemplate other) {
        if (other == null || other.sizeX != sizeX || other.sizeY != sizeY || other.sizeZ != sizeZ) return false;
        for (int i = 0; i < cells.length; i++) if (cells[i] != other.cells[i]) return false;
        return true;
    }

    public static final class Builder {
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        private final BlockMatcher[] cells;

        private Builder(int sizeX, int sizeY, int sizeZ) {
            if (sizeX < 1 || sizeY < 1 || sizeZ < 1) throw new IllegalArgumentException("template sizes must be at least 1");
            long volume = (long) sizeX * sizeY * sizeZ;
            if (volume > 1_000_000L) throw new IllegalArgumentException("a template may hold at most 1000000 cells but would hold " + volume);
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.cells = new BlockMatcher[(int) volume];
        }

        public Builder set(int x, int y, int z, BlockMatcher matcher) {
            if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) throw new IndexOutOfBoundsException("cell " + x + "," + y + "," + z);
            cells[(y * sizeZ + z) * sizeX + x] = matcher;
            return this;
        }

        public Builder fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockMatcher matcher) {
            for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, matcher);
            return this;
        }

        public WDCTemplate build() {
            return new WDCTemplate(sizeX, sizeY, sizeZ, cells.clone());
        }
    }
}
