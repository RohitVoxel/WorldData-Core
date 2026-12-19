package net.wdc.core.world.section;

public final class SectionTier {

    private Tier1State tier1;

    public Tier1State state() {
        return tier1;
    }

    public static boolean gate(long startVersion, long currentVersion, Object startData, Object currentData) {
        return startVersion == currentVersion && startData == currentData && currentData != null;
    }

    public boolean publish(Tier1State candidate, long startVersion, long currentVersion, Object currentData) {
        if (candidate == null || !gate(startVersion, currentVersion, candidate.data, currentData)) return false;
        tier1 = candidate;
        return true;
    }

    public boolean publishWarm(Tier1State candidate, long startVersion, long currentVersion, Object currentData) {
        if (candidate == null || !gate(startVersion, currentVersion, candidate.data, currentData)) return false;
        Tier1State previous = tier1;
        if (previous != null && previous.data != candidate.data) return false;
        tier1 = candidate;
        return true;
    }

    public void drop() {
        tier1 = null;
    }

    public boolean afterSet(Object liveData, int cell, int oldSlot, int newSlot, int newNonEmpty, int[] grownIds, int[] grownTokens) {
        Tier1State state = tier1;
        if (state == null) return true;
        if (liveData != state.data) {
            drop();
            return false;
        }
        if (grownIds != null) {
            Tier1State grown = state.withPalette(grownIds, grownTokens);
            if (grown == null) {
                drop();
                return false;
            }
            state = grown;
        }
        if (!state.applySet(cell, oldSlot, newSlot)) {
            Tier1State cold = state.cold(newNonEmpty);
            cold.acknowledge();
            tier1 = cold;
            return false;
        }
        Tier1State next = state.withNonEmpty(newNonEmpty);
        next.acknowledge();
        tier1 = next;
        return true;
    }

    public long estimatedBytes() {
        Tier1State state = tier1;
        long total = 24L;
        if (state != null) total += state.estimatedBytes();
        return total;
    }
}
