package net.wdc.core.world.live;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.LongSupplier;

public final class LiveHooks {

    private LiveHooks() {}

    public static void afterSetBlockState(LevelChunkSection section, BlockState oldState, BlockState newState) {
        afterSetBlockState(section, -1, 0, 0, oldState, newState);
    }

    public static void afterSetBlockState(LevelChunkSection section, int x, int y, int z, BlockState oldState, BlockState newState) {
        if (!(section instanceof WDCSectionHolder holder)) return;
        WDCSectionAttachment attachment = holder.wdc$attachment();
        if (attachment == null) return;
        WDCChunkAttachment owner = attachment.owner;
        if (owner == null) return;
        if (oldState == newState) {
            LiveSection.acknowledgeNoOpWrite(attachment);
            return;
        }
        attachment.bump();
        owner.bump();
        if (x < 0) owner.markHeightsDirty();
        else if (HeightsMaintenance.isActive(owner)) LiveHeights.onChange(owner, attachment.sectionY, x, y, z, oldState, newState);
        LiveSection.afterSet(section, holder, attachment, x, y, z, oldState, newState);
        LiveSection.markEdited(attachment);
        attachment.heightsStamped = false;
    }

    public static void afterSectionRead(LevelChunkSection section) {
        if (!(section instanceof WDCSectionHolder holder)) return;
        WDCSectionAttachment attachment = holder.wdc$attachment();
        if (attachment == null) return;
        WDCChunkAttachment owner = attachment.owner;
        if (owner == null) return;
        attachment.invalidateTier();
        attachment.bump();
        owner.bump();
        owner.markHeightsDirty();
    }

    public static void afterChunkDataReplaced(Object chunk) {
        if (!(chunk instanceof WDCChunkHolder holder)) return;
        WDCChunkAttachment owner = holder.wdc$attachment();
        if (owner == null || owner.unloaded) return;
        LevelChunkSection[] sections = owner.sections;
        if (sections != null) {
            for (LevelChunkSection section : sections) {
                if (!(section instanceof WDCSectionHolder sectionHolder)) continue;
                WDCSectionAttachment attachment = sectionHolder.wdc$attachment();
                if (attachment == null || attachment.owner == null) continue;
                attachment.invalidateTier();
                attachment.integrityStale = true;
                attachment.heightsStamped = false;
                attachment.bump();
            }
        }
        owner.chunkSummary = null;
        owner.bump();
        owner.markHeightsDirty();
        if (!owner.serverSide) LiveSummary.buildEager(owner);
    }

    public static void afterBiomesChanged(Object chunk) {
        if (!(chunk instanceof WDCChunkHolder holder)) return;
        WDCChunkAttachment owner = holder.wdc$attachment();
        if (owner == null || owner.unloaded) return;
        owner.bump();
    }

    public static void bindChunk(Object chunk, LevelChunkSection[] sections, int chunkX, int chunkZ, int minSectionY, LongSupplier clock) {
        bindChunk(chunk, sections, chunkX, chunkZ, minSectionY, clock, true);
    }

    public static void bindChunk(Object chunk, LevelChunkSection[] sections, int chunkX, int chunkZ, int minSectionY, LongSupplier clock, boolean serverSide) {
        if (!(chunk instanceof WDCChunkHolder holder) || sections == null) return;
        WDCChunkAttachment owner = new WDCChunkAttachment(chunkX, chunkZ, minSectionY, sections.length, clock);
        owner.serverSide = serverSide;
        for (int slot = 0; slot < sections.length; slot++) {
            if (sections[slot] instanceof WDCSectionHolder sectionHolder) {
                sectionHolder.wdc$attach(new WDCSectionAttachment(owner, minSectionY + slot));
            }
        }
        owner.sections = sections;
        if (chunk instanceof LevelChunk levelChunk) owner.chunk = levelChunk;
        holder.wdc$attach(owner);
        owner.tracker = LiveTracker.track(owner, sections.length);
        LiveTopology.changed();
    }

    public static void unbindChunk(Object chunk, LevelChunkSection[] sections) {
        if (!(chunk instanceof WDCChunkHolder holder)) return;
        WDCChunkAttachment owner = holder.wdc$attachment();
        if (owner == null) return;
        if (owner.unloaded) return;
        owner.unloaded = true;
        owner.release();
        LiveTracker.release(owner.tracker);
        LiveTopology.changed();
        if (sections == null) return;
        for (LevelChunkSection section : sections) {
            if (section instanceof WDCSectionHolder sectionHolder) {
                WDCSectionAttachment attachment = sectionHolder.wdc$attachment();
                if (attachment != null) attachment.unbind();
            }
        }
    }
}
