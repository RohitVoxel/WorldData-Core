package net.wdc.core.api.network;

import net.minecraft.world.level.Level;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Pipes;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;

public final class NetworkApi {

    private static final String OPERATION = "pipe network queries (pass a WDCRegionSnapshot to run them from other threads)";

    private static int nodeCap(int requested) {
        int cap = ScanLimits.pipeNodes(WDCConfig.get().maxPipeTraceNodes);
        if (requested < 1) return cap;
        if (requested > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            return cap;
        }
        return requested;
    }

    private static void enter(MonitorApi api, int x, int y, int z) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, WDCApiMonitor.posKey(x, y, z));
    }

    public PipeNetwork tracePipeTopology(Level level, int x, int y, int z, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipeNetwork out) {
        return trace(ScanSupport.live(level, OPERATION), x, y, z, conductors, terminals, maxNodes, out);
    }

    public PipeNetwork tracePipeTopology(WDCRegionSnapshot region, int x, int y, int z, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipeNetwork out) {
        return trace(ScanSupport.snapshot(region), x, y, z, conductors, terminals, maxNodes, out);
    }

    private PipeNetwork trace(VoxelSource source, int x, int y, int z, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipeNetwork out) {
        enter(MonitorApi.TRACE_PIPE_TOPOLOGY, x, y, z);
        PipeNetwork target = out == null ? new PipeNetwork() : out;
        StateTest terminalTest = terminals == null ? null : ScanSupport.test(terminals);
        Pipes.trace(source, x, y, z, ScanSupport.test(conductors), terminalTest, nodeCap(maxNodes), target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }

    public PipePath shortestPipePath(Level level, int fromX, int fromY, int fromZ, int toX, int toY, int toZ, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipePath out) {
        return path(ScanSupport.live(level, OPERATION), fromX, fromY, fromZ, toX, toY, toZ, conductors, terminals, maxNodes, out);
    }

    public PipePath shortestPipePath(WDCRegionSnapshot region, int fromX, int fromY, int fromZ, int toX, int toY, int toZ, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipePath out) {
        return path(ScanSupport.snapshot(region), fromX, fromY, fromZ, toX, toY, toZ, conductors, terminals, maxNodes, out);
    }

    private PipePath path(VoxelSource source, int fx, int fy, int fz, int tx, int ty, int tz, BlockMatcher conductors, BlockMatcher terminals, int maxNodes, PipePath out) {
        enter(MonitorApi.SHORTEST_PIPE_PATH, fx, fy, fz);
        PipePath target = out == null ? new PipePath() : out;
        StateTest terminalTest = terminals == null ? null : ScanSupport.test(terminals);
        Pipes.shortestPath(source, fx, fy, fz, tx, ty, tz, ScanSupport.test(conductors), terminalTest, nodeCap(maxNodes), target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }
}
