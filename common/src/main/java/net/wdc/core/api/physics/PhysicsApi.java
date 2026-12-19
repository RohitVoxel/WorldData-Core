package net.wdc.core.api.physics;

import net.minecraft.world.level.Level;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.LivePartialShapes;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Physics;
import net.wdc.core.world.voxel.VoxelSource;

public final class PhysicsApi {

    public static final double MAX_BLAST_POWER = 100.0;
    private static final String OPERATION = "physics queries (pass a WDCRegionSnapshot to run them from other threads)";

    private static final ThreadLocal<ColliderBuffer> SCRATCH = ThreadLocal.withInitial(ColliderBuffer::new);

    private static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    private static void checkAabb(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (Double.isNaN(minX + minY + minZ + maxX + maxY + maxZ) || Double.isInfinite(minX + minY + minZ + maxX + maxY + maxZ)) {
            throw new IllegalArgumentException("the box must not contain NaN or infinite values");
        }
        ScanSupport.checkBox((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.floor(minZ), (int) Math.floor(maxX), (int) Math.floor(maxY), (int) Math.floor(maxZ));
    }

    public void collectBoxColliders(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, ColliderBuffer out) {
        VoxelSource source = ScanSupport.live(level, OPERATION);
        collect(source, new LivePartialShapes(level), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public void collectBoxColliders(WDCRegionSnapshot region, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, ColliderBuffer out) {
        collect(ScanSupport.snapshot(region), Physics.UNRESOLVED, minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    private void collect(VoxelSource source, Physics.PartialShapes partial, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, ColliderBuffer out) {
        enter(MonitorApi.COLLECT_BOX_COLLIDERS, WDCApiMonitor.posKey((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.floor(minZ)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        checkAabb(minX, minY, minZ, maxX, maxY, maxZ);
        Physics.collect(source, ScanSupport.rules().classes, partial, minX, minY, minZ, maxX, maxY, maxZ, out);
        if (out.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
    }

    public void sampleBuoyancy(Level level, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, BuoyancyResult out) {
        buoyancy(ScanSupport.live(level, OPERATION), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public void sampleBuoyancy(WDCRegionSnapshot region, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, BuoyancyResult out) {
        buoyancy(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    private void buoyancy(VoxelSource source, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, BuoyancyResult out) {
        enter(MonitorApi.SAMPLE_BUOYANCY, WDCApiMonitor.posKey((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.floor(minZ)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        checkAabb(minX, minY, minZ, maxX, maxY, maxZ);
        Physics.buoyancy(source, ScanSupport.rules().registry, minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public void findGroundSupport(Level level, double minX, double minZ, double maxX, double maxZ, double footY, double maxDrop, SupportResult out) {
        support(ScanSupport.live(level, OPERATION), new LivePartialShapes(level), minX, minZ, maxX, maxZ, footY, maxDrop, out);
    }

    public void findGroundSupport(WDCRegionSnapshot region, double minX, double minZ, double maxX, double maxZ, double footY, double maxDrop, SupportResult out) {
        support(ScanSupport.snapshot(region), Physics.UNRESOLVED, minX, minZ, maxX, maxZ, footY, maxDrop, out);
    }

    private void support(VoxelSource source, Physics.PartialShapes partial, double minX, double minZ, double maxX, double maxZ, double footY, double maxDrop, SupportResult out) {
        enter(MonitorApi.FIND_GROUND_SUPPORT, WDCApiMonitor.posKey((int) Math.floor(minX), (int) Math.floor(footY), (int) Math.floor(minZ)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        checkAabb(minX, footY - maxDrop, minZ, maxX, footY, maxZ);
        Physics.groundSupport(source, ScanSupport.rules().classes, partial, SCRATCH.get(), minX, minZ, maxX, maxZ, footY, maxDrop, out);
    }

    public void traceBlastRays(Level level, double ox, double oy, double oz, double radius, double power, BlastResult out) {
        blast(ScanSupport.live(level, OPERATION), ox, oy, oz, radius, power, 1.0, out);
    }

    public void traceBlastRays(Level level, double ox, double oy, double oz, double radius, double power, double strengthFactor, BlastResult out) {
        blast(ScanSupport.live(level, OPERATION), ox, oy, oz, radius, power, strengthFactor, out);
    }

    public void traceBlastRays(WDCRegionSnapshot region, double ox, double oy, double oz, double radius, double power, BlastResult out) {
        blast(ScanSupport.snapshot(region), ox, oy, oz, radius, power, 1.0, out);
    }

    public void traceBlastRays(WDCRegionSnapshot region, double ox, double oy, double oz, double radius, double power, double strengthFactor, BlastResult out) {
        blast(ScanSupport.snapshot(region), ox, oy, oz, radius, power, strengthFactor, out);
    }

    private void blast(VoxelSource source, double ox, double oy, double oz, double radius, double power, double strengthFactor, BlastResult out) {
        enter(MonitorApi.TRACE_BLAST_RAYS, WDCApiMonitor.posKey((int) Math.floor(ox), (int) Math.floor(oy), (int) Math.floor(oz)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        if (Double.isNaN(ox + oy + oz) || Double.isInfinite(ox + oy + oz)) throw new IllegalArgumentException("the origin must be finite");
        if (power > MAX_BLAST_POWER) throw new IllegalArgumentException("power must be at most " + MAX_BLAST_POWER + " but was " + power);
        if (strengthFactor < 0.7 || strengthFactor > 1.3) throw new IllegalArgumentException("strengthFactor must be within 0.7..1.3 but was " + strengthFactor);
        ScanSupport.checkRadius((int) Math.ceil(radius), "radius");
        Physics.blast(source, ScanSupport.rules().classes, ox, oy, oz, radius, power, strengthFactor, out);
    }
}
