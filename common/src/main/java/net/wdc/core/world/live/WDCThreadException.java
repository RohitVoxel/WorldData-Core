package net.wdc.core.world.live;

public final class WDCThreadException extends IllegalStateException {

    public WDCThreadException(String operation) {
        super("WorldData Core " + operation + " reads live world data and must run on the thread that owns the level "
                + "(server thread for server levels, render thread for client levels)");
    }
}
