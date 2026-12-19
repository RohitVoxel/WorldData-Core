package net.wdc.core.world.live;

import java.util.concurrent.atomic.AtomicInteger;

public final class LiveTopology {

    private static final AtomicInteger EPOCH = new AtomicInteger();

    private LiveTopology() {}

    public static int epoch() {
        return EPOCH.get();
    }

    static void changed() {
        EPOCH.incrementAndGet();
    }
}
