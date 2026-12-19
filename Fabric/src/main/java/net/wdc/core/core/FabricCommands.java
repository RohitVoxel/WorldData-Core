package net.wdc.core.core;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.wdc.core.debug.WDCDebugCommands;

import java.util.concurrent.atomic.AtomicBoolean;

final class FabricCommands {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private FabricCommands() {}

    static void register() {
        if (!REGISTERED.compareAndSet(false, true)) return;
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(WDCDebugCommands.buildRoot()));
    }
}
