package net.wdc.core.world.live;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.world.section.IntegrityPolicy;
import net.wdc.core.world.section.SectionSignature;
import net.wdc.core.world.section.SectionTier;
import net.wdc.core.world.section.Tier1State;
import net.wdc.core.world.section.StorageProbe;

import java.util.Arrays;

final class LiveSection {

    private LiveSection() {}

    static int nonEmptyOf(LevelChunkSection section) {
        return section instanceof WDCSectionHolder holder ? holder.wdc$nonEmptyBlockCount() : -1;
    }

    static WDCSectionAttachment boundAttachment(LevelChunkSection section) {
        if (!(section instanceof WDCSectionHolder holder)) return null;
        WDCSectionAttachment attachment = holder.wdc$attachment();
        return attachment != null && attachment.owner != null ? attachment : null;
    }

    static Tier1State stateOf(WDCSectionAttachment attachment) {
        SectionTier tier = attachment.tierOrNull();
        return tier == null ? null : tier.state();
    }

    static Tier1State base(LevelChunkSection section, WDCSectionAttachment attachment, LiveStates states) {
        PalettedContainer<BlockState> container = section.getStates();
        Object live = PalettedAccess.dataOf(container);
        if (live == null) return null;
        SectionTier tier = attachment.tier();
        Tier1State current = tier.state();
        int stamp = states.stamp();
        if (current != null && current.data == live && current.stamp == stamp) return current;
        return rebuild(section, attachment, tier, container, live, states, stamp, current != null && current.data != live);
    }

    private static Tier1State rebuild(LevelChunkSection section, WDCSectionAttachment attachment, SectionTier tier,
                                      PalettedContainer<BlockState> container, Object live, LiveStates states, int stamp, boolean swapped) {
        long startVersion = attachment.sectionVersion;
        PalettedAccess view = attachment.access();
        int kind = view.refresh(container);
        if (view.data() != live) return null;
        int nonEmpty = nonEmptyOf(section);
        Tier1State built;
        try {
            built = construct(view, kind, live, nonEmpty, stamp, states);
        } catch (RuntimeException failure) {
            PalettedAccess.noteFailure(failure);
            built = Tier1State.none(live, nonEmpty, stamp);
        }
        if (!tier.publish(built, startVersion, attachment.sectionVersion, PalettedAccess.dataOf(container))) {
            WDCMetrics.increment(WDCMetrics.Counter.SECTION_BUILD_DISCARDED);
            return null;
        }
        WDCChunkAttachment chunk = attachment.owner;
        if (chunk != null) chunk.chunkSummary = null;
        if (swapped) tamper(attachment, Tier1State.VERIFY_STRUCTURAL);
        attachment.reaccount();
        WDCMetrics.increment(WDCMetrics.Counter.SECTION_TIER_BUILT);
        return built;
    }

    private static Tier1State construct(PalettedAccess view, int kind, Object live, int nonEmpty, int stamp, LiveStates states) {
        if (kind == PalettedAccess.KIND_SINGLE) {
            BlockState only = view.valueFor(0);
            return Tier1State.uniform(live, states.idOf(only), states.tokenOf(only), nonEmpty, stamp);
        }
        if (kind == PalettedAccess.KIND_INDIRECT) {
            int size = Math.max(view.paletteSize(), 1);
            int[] ids = new int[size];
            int[] tokens = new int[size];
            for (int i = 0; i < size; i++) {
                BlockState state = view.valueFor(i);
                ids[i] = states.idOf(state);
                tokens[i] = states.tokenOf(state);
            }
            return Tier1State.packed(live, view.rawWords(), view.bits(), ids, tokens, nonEmpty, stamp, view.probe());
        }
        return Tier1State.none(live, nonEmpty, stamp);
    }

    static int coldId(LevelChunkSection section, WDCSectionAttachment attachment, int index, LiveStates states) {
        Tier1State state = base(section, attachment, states);
        if (state != null && state.isUsable()) {
            int id = state.idAt(index);
            if (id != Tier1State.STALE) return id;
            attachment.invalidateTier();
            state = base(section, attachment, states);
            if (state != null && state.isUsable()) {
                id = state.idAt(index);
                if (id != Tier1State.STALE) return id;
            }
        }
        return states.idOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
    }

    static int coldToken(LevelChunkSection section, WDCSectionAttachment attachment, int index, LiveStates states) {
        Tier1State state = base(section, attachment, states);
        if (state != null && state.isUsable()) {
            int token = state.tokenAt(index);
            if (token != Tier1State.STALE) return token;
            attachment.invalidateTier();
            state = base(section, attachment, states);
            if (state != null && state.isUsable()) {
                token = state.tokenAt(index);
                if (token != Tier1State.STALE) return token;
            }
        }
        return states.tokenOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
    }

    static Tier1State warm(LevelChunkSection section, WDCSectionAttachment attachment, LiveStates states) {
        Tier1State state = base(section, attachment, states);
        if (state == null || !state.isPacked()) return state;
        SectionTier tier = attachment.tier();
        if (state.isWarm()) {
            int verdict = verdictOf(section, state);
            if (verdict == Tier1State.VERIFY_OK) return state;
            if (verdict == Tier1State.VERIFY_RAW_ACCESS && state.countsMatchRaw()) {
                state.acknowledge();
                attachment.reaccount();
                WDCMetrics.increment(WDCMetrics.Counter.RAW_ACCESS_BENIGN);
                return state;
            }
            tamper(attachment, verdict);
            attachment.invalidateTier();
            state = base(section, attachment, states);
            if (state == null || !state.isPacked()) return state;
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            long startVersion = attachment.sectionVersion;
            Tier1State warm = state.warm();
            if (warm == null) {
                attachment.invalidateTier();
                state = base(section, attachment, states);
                if (state == null || !state.isPacked()) return state;
                continue;
            }
            if (!tier.publishWarm(warm, startVersion, attachment.sectionVersion, PalettedAccess.dataOf(section.getStates()))) {
                WDCMetrics.increment(WDCMetrics.Counter.SECTION_BUILD_DISCARDED);
                return null;
            }
            attachment.reaccount();
            LiveStats.countsRebuilt();
            WDCMetrics.increment(WDCMetrics.Counter.SECTION_TIER_WARMED);
            return warm;
        }
        return null;
    }

    private static int verdictOf(LevelChunkSection section, Tier1State state) {
        return state.verify(PalettedAccess.dataOf(section.getStates()), nonEmptyOf(section));
    }

    static void tamper(WDCSectionAttachment attachment, int verdict) {
        WDCMetrics.increment(verdict == Tier1State.VERIFY_SIGNATURE ? WDCMetrics.Counter.TAMPER_SIGNATURE
                : verdict == Tier1State.VERIFY_WRITES || verdict == Tier1State.VERIFY_RAW_ACCESS ? WDCMetrics.Counter.TAMPER_WRITES : WDCMetrics.Counter.TAMPER_STRUCTURAL);
        WDCChunkAttachment owner = attachment.owner;
        attachment.bump();
        if (owner == null) return;
        owner.bump();
        owner.markHeightsDirty();
    }

    static void afterSet(LevelChunkSection section, WDCSectionHolder holder, WDCSectionAttachment attachment,
                         int x, int y, int z, BlockState oldState, BlockState newState) {
        SectionTier tier = attachment.tierOrNull();
        Tier1State state = tier == null ? null : tier.state();
        if (state == null) return;
        PalettedContainer<BlockState> container = section.getStates();
        Object live = PalettedAccess.dataOf(container);
        if (live == null || live != state.data || x < 0 || !state.isPacked()) {
            attachment.invalidateTier();
            return;
        }
        PalettedAccess view = attachment.access();
        view.refresh(container);
        int size = view.paletteSize();
        int[] grownIds = null;
        int[] grownTokens = null;
        if (size > state.ids.length) {
            LiveStates states = LiveStates.get();
            grownIds = Arrays.copyOf(state.ids, size);
            grownTokens = Arrays.copyOf(state.tokens, size);
            for (int i = state.ids.length; i < size; i++) {
                BlockState added = view.valueFor(i);
                grownIds[i] = states.idOf(added);
                grownTokens[i] = states.tokenOf(added);
            }
        }
        int index = (y << 8) | (z << 4) | x;
        int oldSlot = view.indexOf(oldState);
        int newSlot = view.indexOf(newState);
        boolean applied = tier.afterSet(live, index, oldSlot, newSlot, holder.wdc$nonEmptyBlockCount(), grownIds, grownTokens);
        WDCChunkAttachment owner = attachment.owner;
        if (!applied) {
            if (owner != null) owner.chunkSummary = null;
        } else if (owner != null && owner.chunkSummary != null) {
            LiveSummary.adjust(attachment, tier.state(), oldSlot, newSlot);
        }
        attachment.reaccount();
    }

    static int writesOf(LevelChunkSection section, PalettedAccess view) {
        view.refresh(section.getStates());
        StorageProbe probe = view.probe();
        return probe == null ? 0 : probe.wdc$writes();
    }

    static long signatureOf(LevelChunkSection section, PalettedAccess view) {
        int kind = view.refresh(section.getStates());
        if (kind != PalettedAccess.KIND_INDIRECT && kind != PalettedAccess.KIND_GLOBAL) return 0L;
        long[] words = view.rawWords();
        return words == null ? 0L : SectionSignature.of(words);
    }

    static void invalidate(WDCSectionAttachment attachment) {
        WDCChunkAttachment owner = attachment.owner;
        attachment.invalidateTier();
        attachment.integrityStale = true;
        attachment.heightsStamped = false;
        attachment.bump();
        if (owner == null) return;
        owner.bump();
        owner.markHeightsDirty();
    }

    static void acknowledgeNoOpWrite(WDCSectionAttachment attachment) {
        Tier1State state = stateOf(attachment);
        if (state != null) state.acknowledge();
        markEdited(attachment);
        attachment.heightsStamped = false;
    }

    static void markEdited(WDCSectionAttachment attachment) {
        if (IntegrityPolicy.detectSilentRawWordEdits()) attachment.integrityStale = true;
    }

    static void verifyIntegrity(LevelChunkSection section, WDCSectionAttachment attachment) {
        PalettedAccess view = attachment.access();
        int kind = view.refresh(section.getStates());
        Object live = view.data();
        StorageProbe probe = view.probe();
        int writes = probe == null ? 0 : probe.wdc$writes();
        int rawAccess = probe == null ? 0 : probe.wdc$rawAccesses();
        boolean hashable = (kind == PalettedAccess.KIND_INDIRECT || kind == PalettedAccess.KIND_GLOBAL) && view.rawWords() != null;
        long signature = hashable ? SectionSignature.of(view.rawWords()) : 0L;
        if (!attachment.integrityKnown || attachment.integrityStale || attachment.integrityData != live) {
            attachment.integrityBaseline(live, writes, rawAccess, signature);
            return;
        }
        int verdict = Tier1State.VERIFY_OK;
        if (writes != attachment.integrityWrites) verdict = Tier1State.VERIFY_WRITES;
        else if (hashable && signature != attachment.integritySignature) verdict = Tier1State.VERIFY_SIGNATURE;
        if (verdict != Tier1State.VERIFY_OK) {
            tamper(attachment, verdict);
            attachment.invalidateTier();
        }
        attachment.integrityBaseline(live, writes, rawAccess, signature);
    }
}
