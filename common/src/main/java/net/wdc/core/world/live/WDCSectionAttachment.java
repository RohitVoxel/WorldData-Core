package net.wdc.core.world.live;

import net.wdc.core.world.section.SectionTier;
import net.wdc.core.world.section.Tier1State;

import java.util.concurrent.atomic.AtomicLongFieldUpdater;

public final class WDCSectionAttachment {

    private static final AtomicLongFieldUpdater<WDCSectionAttachment> VERSION =
            AtomicLongFieldUpdater.newUpdater(WDCSectionAttachment.class, "sectionVersion");

    public volatile WDCChunkAttachment owner;
    public final int sectionY;
    public volatile long sectionVersion = 1L;

    Object heightsData;
    int heightsNonEmpty;
    int heightsWrites;
    boolean heightsStamped;

    Object integrityData;
    long integritySignature;
    int integrityWrites;
    int integrityRaw;
    boolean integrityKnown;
    boolean integrityStale;

    private SectionTier tier;
    private long accountedBytes;
    private boolean accountedWarm;
    private PalettedAccess access;

    public WDCSectionAttachment(WDCChunkAttachment owner, int sectionY) {
        this.owner = owner;
        this.sectionY = sectionY;
    }

    public PalettedAccess access() {
        PalettedAccess view = access;
        if (view == null) {
            view = new PalettedAccess();
            access = view;
        }
        return view;
    }

    SectionTier tier() {
        SectionTier current = tier;
        if (current == null) {
            current = new SectionTier();
            tier = current;
        }
        return current;
    }

    SectionTier tierOrNull() {
        return tier;
    }

    public boolean hasCounts() {
        SectionTier current = tier;
        Tier1State state = current == null ? null : current.state();
        return state != null && state.isWarm() && state.isPacked();
    }

    public boolean tokenSet() {
        SectionTier current = tier;
        return current != null && current.state() != null;
    }

    public boolean isBound() {
        return owner != null;
    }

    void integrityBaseline(Object data, int writes, int rawAccess, long signature) {
        integrityData = data;
        integrityWrites = writes;
        integrityRaw = rawAccess;
        integritySignature = signature;
        integrityKnown = true;
        integrityStale = false;
    }

    long bump() {
        return VERSION.incrementAndGet(this);
    }

    void invalidateTier() {
        WDCChunkAttachment chunk = owner;
        if (chunk != null) chunk.chunkSummary = null;
        SectionTier current = tier;
        if (current == null) return;
        current.drop();
        reaccount();
    }

    public int[] countsSnapshot() {
        SectionTier current = tier;
        Tier1State state = current == null ? null : current.state();
        return state == null || !state.isPacked() || state.counts == null ? null : state.counts.clone();
    }

    void reaccount() {
        SectionTier current = tier;
        long bytes = current == null ? 0L : current.estimatedBytes();
        Tier1State state = current == null ? null : current.state();
        boolean warm = state != null && state.isWarm() && state.isPacked();
        LiveStats.tierBytes(bytes - accountedBytes);
        LiveStats.warmTiers((warm ? 1 : 0) - (accountedWarm ? 1 : 0));
        accountedBytes = bytes;
        accountedWarm = warm;
    }

    public void unbind() {
        WDCChunkAttachment chunk = owner;
        if (chunk != null) chunk.chunkSummary = null;
        owner = null;
        SectionTier current = tier;
        tier = null;
        if (current != null) current.drop();
        reaccount();
        access = null;
        heightsData = null;
        heightsStamped = false;
        integrityData = null;
        integrityKnown = false;
    }
}
