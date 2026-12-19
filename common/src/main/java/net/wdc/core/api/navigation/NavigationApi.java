package net.wdc.core.api.navigation;

import net.minecraft.world.level.Level;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Navigation;
import net.wdc.core.world.voxel.VoxelSource;

public final class NavigationApi {

    private static final String OPERATION = "navigation queries (pass a WDCRegionSnapshot to run them from other threads)";
    private static final ThreadLocal<byte[]> GRID_SCRATCH = ThreadLocal.withInitial(() -> new byte[0]);

    private static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    private static void checkMob(double width, double height) {
        if (!(width > 0.0) || !(height > 0.0) || width > 16.0 || height > 64.0) {
            throw new IllegalArgumentException("mob size must be within 0 < width <= 16 and 0 < height <= 64 but was " + width + "x" + height);
        }
    }

    public int classifyNode(Level level, int x, int y, int z, double mobHeight, double mobWidth, int navFlags) {
        return node(ScanSupport.live(level, OPERATION), x, y, z, mobHeight, mobWidth, navFlags);
    }

    public int classifyNode(WDCRegionSnapshot region, int x, int y, int z, double mobHeight, double mobWidth, int navFlags) {
        return node(ScanSupport.snapshot(region), x, y, z, mobHeight, mobWidth, navFlags);
    }

    private int node(VoxelSource source, int x, int y, int z, double mobHeight, double mobWidth, int flags) {
        enter(MonitorApi.CLASSIFY_NODE, WDCApiMonitor.posKey(x, y, z));
        checkMob(mobWidth, mobHeight);
        return Navigation.classifyNode(source, ScanSupport.rules().classes, x, y, z, mobWidth, mobHeight, flags);
    }

    public long classifyNodeMask(Level level, int x, int y, int z, double mobHeight, double mobWidth, int navFlags) {
        return mask(ScanSupport.live(level, OPERATION), x, y, z, mobHeight, mobWidth, navFlags);
    }

    public long classifyNodeMask(WDCRegionSnapshot region, int x, int y, int z, double mobHeight, double mobWidth, int navFlags) {
        return mask(ScanSupport.snapshot(region), x, y, z, mobHeight, mobWidth, navFlags);
    }

    private long mask(VoxelSource source, int x, int y, int z, double mobHeight, double mobWidth, int flags) {
        enter(MonitorApi.CLASSIFY_NODE_MASK, WDCApiMonitor.posKey(x, y, z));
        checkMob(mobWidth, mobHeight);
        return Navigation.nodeMask(source, ScanSupport.rules().classes, x, y, z, mobWidth, mobHeight, flags);
    }

    public void fillPathGrid(Level level, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, int navFlags, byte[] outPathTypes) {
        grid(ScanSupport.live(level, OPERATION), minX, minY, minZ, sizeX, sizeY, sizeZ, navFlags, outPathTypes);
    }

    public void fillPathGrid(WDCRegionSnapshot region, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, int navFlags, byte[] outPathTypes) {
        grid(ScanSupport.snapshot(region), minX, minY, minZ, sizeX, sizeY, sizeZ, navFlags, outPathTypes);
    }

    private void grid(VoxelSource source, int minX, int minY, int minZ, int sx, int sy, int sz, int flags, byte[] out) {
        enter(MonitorApi.FILL_PATH_GRID, WDCApiMonitor.posKey(minX, minY, minZ));
        if (out == null) throw new IllegalArgumentException("outPathTypes must not be null");
        if (sx < 1 || sy < 1 || sz < 1) throw new IllegalArgumentException("sizes must be at least 1 but were " + sx + "x" + sy + "x" + sz);
        long volume = (long) sx * sy * sz;
        int cap = ScanLimits.pathGridVolume(WDCConfig.get().maxPathGridVolume);
        if (volume > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("the grid holds " + volume + " cells but the limit is " + cap + " (maxPathGridVolume)");
        }
        if (out.length < volume) throw new IllegalArgumentException("outPathTypes must hold at least " + volume + " entries but has " + out.length);
        int padded = (sx + 2) * (sy + 2) * (sz + 2);
        byte[] scratch = GRID_SCRATCH.get();
        if (scratch.length < padded) {
            scratch = new byte[Math.max(padded, 1024)];
            GRID_SCRATCH.set(scratch);
        }
        Navigation.fillGrid(source, ScanSupport.rules().classes, minX, minY, minZ, sx, sy, sz, flags, out, scratch);
    }

    public int canStepBetween(Level level, int x1, int y1, int z1, int x2, int y2, int z2, double maxStepUp, double maxDrop, double mobHeight, int navFlags) {
        return step(ScanSupport.live(level, OPERATION), x1, y1, z1, x2, y2, z2, maxStepUp, maxDrop, mobHeight, navFlags);
    }

    public int canStepBetween(WDCRegionSnapshot region, int x1, int y1, int z1, int x2, int y2, int z2, double maxStepUp, double maxDrop, double mobHeight, int navFlags) {
        return step(ScanSupport.snapshot(region), x1, y1, z1, x2, y2, z2, maxStepUp, maxDrop, mobHeight, navFlags);
    }

    private int step(VoxelSource source, int x1, int y1, int z1, int x2, int y2, int z2, double maxStepUp, double maxDrop, double mobHeight, int flags) {
        enter(MonitorApi.CAN_STEP_BETWEEN, WDCApiMonitor.posKey(x1, y1, z1));
        checkMob(1.0, mobHeight);
        if (maxStepUp < 0.0 || maxDrop < 0.0) throw new IllegalArgumentException("maxStepUp and maxDrop must not be negative");
        return Navigation.canStep(source, ScanSupport.rules().classes, x1, y1, z1, x2, y2, z2, maxStepUp, maxDrop, mobHeight, flags);
    }
}
