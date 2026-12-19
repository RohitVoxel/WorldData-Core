package net.wdc.core.api.maps;

public final class LineSampleBuffer {

    public static final byte LOADED = 0;
    public static final byte UNLOADED = 1;
    public static final int UNKNOWN = Integer.MIN_VALUE;

    public final int[] x;
    public final int[] z;
    public final int[] topY;
    public final int[] stateId;
    public final int[] fluidTopY;
    public final byte[] status;
    public int count;

    public LineSampleBuffer(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be at least 1");
        x = new int[capacity];
        z = new int[capacity];
        topY = new int[capacity];
        stateId = new int[capacity];
        fluidTopY = new int[capacity];
        status = new byte[capacity];
    }

    public int capacity() {
        return x.length;
    }

    public static int requiredSamples(int x1, int z1, int x2, int z2, int step) {
        if (step < 1) throw new IllegalArgumentException("step must be at least 1 but was " + step);
        double dx = (double) x2 - x1;
        double dz = (double) z2 - z1;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length == 0.0) return 1;
        long segments = Math.max(1L, (long) Math.ceil(length / step));
        if (segments >= Integer.MAX_VALUE - 1L) throw new IllegalArgumentException("the line would need more than " + Integer.MAX_VALUE + " samples");
        return (int) segments + 1;
    }
}
