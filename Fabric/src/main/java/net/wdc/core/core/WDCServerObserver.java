package net.wdc.core.core;

import net.wdc.core.api.WDCTickPhase;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class WDCServerObserver implements ModInitializer {

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(ServerObserver::onServerStarting);
        ServerLifecycleEvents.SERVER_STARTED.register(ServerObserver::onServerStarted);
        ServerTickEvents.START_SERVER_TICK.addPhaseOrdering(WDCTickPhase.BEGIN, Event.DEFAULT_PHASE);
        ServerTickEvents.END_SERVER_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, WDCTickPhase.DRAIN);
        ServerTickEvents.START_SERVER_TICK.register(WDCTickPhase.BEGIN, ServerObserver::onTickPre);
        ServerTickEvents.END_SERVER_TICK.register(WDCTickPhase.DRAIN, ServerObserver::onTickPost);
        ServerChunkEvents.CHUNK_LOAD.register(ServerObserver::onChunkLoad);
        ServerChunkEvents.CHUNK_UNLOAD.register(ServerObserver::onChunkUnload);
        ServerLifecycleEvents.SERVER_STOPPING.register(ServerObserver::onServerStopping);
    }
}
