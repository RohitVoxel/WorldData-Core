package net.wdc.core.api.world;

public final class LocateResult {

    public enum Status {
        FOUND,
        NOT_FOUND,
        CANCELLED,
        UNKNOWN_TARGET,
        UNAVAILABLE_ON_CLIENT,
        FAILED
    }

    public final Status status;
    public final String targetId;
    public final String foundId;
    public final int x;
    public final int y;
    public final int z;
    public final double distanceBlocks;
    public final boolean exact;
    public final long checked;
    public final String message;

    public LocateResult(Status status, String targetId, String foundId, int x, int y, int z, double distanceBlocks, boolean exact, long checked, String message) {
        this.status = status;
        this.targetId = targetId;
        this.foundId = foundId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.distanceBlocks = distanceBlocks;
        this.exact = exact;
        this.checked = checked;
        this.message = message;
    }

    public static LocateResult without(Status status, String targetId, long checked, String message) {
        return new LocateResult(status, targetId, null, 0, 0, 0, Double.NaN, false, checked, message);
    }

    public boolean found() {
        return status == Status.FOUND;
    }

    public int chunkX() {
        return x >> 4;
    }

    public int chunkZ() {
        return z >> 4;
    }
}
