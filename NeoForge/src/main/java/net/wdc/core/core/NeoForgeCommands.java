package net.wdc.core.core;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.wdc.core.debug.WDCDebugCommands;

import java.util.concurrent.atomic.AtomicBoolean;

final class NeoForgeCommands {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private NeoForgeCommands() {}

    static void register() {
        if (!REGISTERED.compareAndSet(false, true)) return;
        NeoForge.EVENT_BUS.addListener(NeoForgeCommands::onRegisterCommands);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(WDCDebugCommands.buildRoot());
    }
}
