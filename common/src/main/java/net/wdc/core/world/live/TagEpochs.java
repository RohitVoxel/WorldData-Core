package net.wdc.core.world.live;

import net.wdc.core.api.request.WDCSide;

import java.util.concurrent.atomic.AtomicInteger;

public final class TagEpochs {

    private static final AtomicInteger SERVER = new AtomicInteger();
    private static final AtomicInteger CLIENT = new AtomicInteger();

    private TagEpochs() {}

    public static int epoch(WDCSide side) {
        return side == WDCSide.CLIENT ? CLIENT.get() : SERVER.get();
    }

    public static void bump(WDCSide side) {
        (side == WDCSide.CLIENT ? CLIENT : SERVER).incrementAndGet();
    }
}
