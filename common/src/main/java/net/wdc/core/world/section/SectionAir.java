package net.wdc.core.world.section;

import net.wdc.core.world.storage.BlockToken;

public final class SectionAir {

    public static final int UNKNOWN = -1;

    private SectionAir() {}

    public static int count(Tier1State state) {
        if (state == null || !state.isUsable()) return UNKNOWN;
        if (state.isUniform()) return BlockToken.isAir(state.uniformToken) ? SectionDecode.CELLS : 0;
        int[] counts = state.counts;
        if (counts == null) return UNKNOWN;
        int[] tokens = state.tokens;
        int limit = Math.min(tokens.length, counts.length);
        int total = 0;
        for (int slot = 0; slot < limit; slot++) {
            if (counts[slot] > 0 && BlockToken.isAir(tokens[slot])) total += counts[slot];
        }
        return total;
    }

    public static int mark(Tier1State state, boolean[] hit) {
        if (state == null || !state.isPacked() || state.counts == null) return UNKNOWN;
        java.util.Arrays.fill(hit, false);
        int[] counts = state.counts;
        int[] tokens = state.tokens;
        int limit = Math.min(Math.min(tokens.length, counts.length), hit.length);
        int total = 0;
        for (int slot = 0; slot < limit; slot++) {
            if (counts[slot] > 0 && BlockToken.isAir(tokens[slot])) {
                hit[slot] = true;
                total += counts[slot];
            }
        }
        return total;
    }
}
