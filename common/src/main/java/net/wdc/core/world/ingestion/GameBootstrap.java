package net.wdc.core.world.ingestion;

import net.minecraft.server.Bootstrap;

public final class GameBootstrap {

    private static volatile boolean ready;

    private GameBootstrap() {}

    public static boolean isReady() {
        if (ready) return true;
        try {
            Bootstrap.checkBootstrapCalled(() -> "WorldData Core");
            ready = true;
            return true;
        } catch (RuntimeException notBootstrapped) {
            return false;
        }
    }
}
