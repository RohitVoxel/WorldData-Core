package net.wdc.core.world.live;

import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.world.section.ChunkSummary;
import net.wdc.core.world.section.Tier1State;

public final class LiveSummary {

    private LiveSummary() {}

    public static ChunkSummary ensure(WDCChunkAttachment owner) {
        if (owner == null || owner.unloaded) return null;
        LevelChunkSection[] sections = owner.sections;
        if (sections == null || sections.length > 64) return null;
        ChunkSummary summary = owner.chunkSummary;
        if (summary != null) {
            if (intact(summary, sections)) return summary;
            owner.chunkSummary = null;
        }
        return build(owner, sections, owner.now());
    }

    public static void buildEager(WDCChunkAttachment owner) {
        try {
            ensure(owner);
        } catch (RuntimeException | LinkageError failure) {
            PalettedAccess.noteFailure(failure);
            if (owner != null) owner.chunkSummary = null;
        }
    }

    private static boolean intact(ChunkSummary summary, LevelChunkSection[] sections) {
        long global = summary.globalMask();
        for (int slot = 0; slot < sections.length; slot++) {
            if ((global >>> slot & 1L) != 0L) continue;
            LevelChunkSection section = sections[slot];
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment == null) return false;
            Tier1State state = LiveSection.stateOf(attachment);
            if (state == null) return false;
            if (state.verify(PalettedAccess.dataOf(section.getStates()), LiveSection.nonEmptyOf(section)) != Tier1State.VERIFY_OK) return false;
        }
        return true;
    }

    private static ChunkSummary build(WDCChunkAttachment owner, LevelChunkSection[] sections, long now) {
        LiveStates states = LiveStates.get();
        ChunkSummary summary = new ChunkSummary();
        for (int slot = 0; slot < sections.length; slot++) {
            LevelChunkSection section = sections[slot];
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment == null) {
                summary.markGlobal(slot);
                continue;
            }
            Tier1State state = LiveSection.warm(section, attachment, states);
            if (state == null || !state.isUsable()) {
                summary.markGlobal(slot);
                continue;
            }
            if (state.isUniform()) {
                summary.add(state.uniformId, slot, PalettedAccess.CELLS);
                continue;
            }
            if (!state.isWarm()) {
                summary.markGlobal(slot);
                continue;
            }
            int[] ids = state.ids;
            int[] counts = state.counts;
            for (int i = 0; i < ids.length && i < counts.length; i++) {
                if (counts[i] > 0) summary.add(ids[i], slot, counts[i]);
            }
        }
        summary.verified(now);
        owner.chunkSummary = summary;
        WDCMetrics.increment(WDCMetrics.Counter.CHUNK_SUMMARY_BUILT);
        return summary;
    }

    static void adjust(WDCSectionAttachment attachment, Tier1State state, int oldSlot, int newSlot) {
        WDCChunkAttachment owner = attachment.owner;
        if (owner == null) return;
        ChunkSummary summary = owner.chunkSummary;
        if (summary == null) return;
        if (state == null || !state.isPacked() || !state.isWarm() || oldSlot < 0 || newSlot < 0
                || oldSlot >= state.ids.length || newSlot >= state.ids.length || oldSlot >= state.counts.length || newSlot >= state.counts.length) {
            owner.chunkSummary = null;
            return;
        }
        int section = attachment.sectionY - owner.minSectionY;
        boolean removed = summary.adjust(state.ids[oldSlot], section, -1, state.counts[oldSlot] > 0);
        boolean added = summary.adjust(state.ids[newSlot], section, 1, true);
        if (!removed || !added) owner.chunkSummary = null;
    }

    public static int countIn(ChunkSummary summary, LevelChunkSection[] sections, BlockMatcher matcher) {
        if (matcher.isNone()) return 0;
        BlockMatcher.View verdicts = matcher.view();
        int total = 0;
        for (int entry = 0; entry < summary.size(); entry++) {
            int count = summary.countAt(entry);
            if (count > 0 && verdicts.test(summary.idAt(entry))) total += count;
        }
        long global = summary.globalMask();
        while (global != 0L) {
            int slot = Long.numberOfTrailingZeros(global);
            global &= global - 1L;
            if (slot < sections.length) total += LiveScan.count(sections[slot], matcher);
        }
        return total;
    }

    public static boolean hasIn(ChunkSummary summary, LevelChunkSection[] sections, BlockMatcher matcher) {
        if (matcher.isNone()) return false;
        BlockMatcher.View verdicts = matcher.view();
        for (int entry = 0; entry < summary.size(); entry++) {
            if (summary.countAt(entry) > 0 && verdicts.test(summary.idAt(entry))) return true;
        }
        long global = summary.globalMask();
        while (global != 0L) {
            int slot = Long.numberOfTrailingZeros(global);
            global &= global - 1L;
            if (slot < sections.length && LiveScan.has(sections[slot], matcher)) return true;
        }
        return false;
    }

    public static long sectionsOf(ChunkSummary summary, BlockMatcher matcher) {
        if (matcher.isNone()) return 0L;
        BlockMatcher.View verdicts = matcher.view();
        long union = summary.globalMask();
        for (int entry = 0; entry < summary.size(); entry++) {
            if (summary.countAt(entry) > 0 && verdicts.test(summary.idAt(entry))) union |= summary.maskAt(entry);
        }
        return union;
    }
}
