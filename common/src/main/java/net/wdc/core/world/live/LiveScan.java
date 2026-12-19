package net.wdc.core.world.live;

import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.request.BlockMatchers;
import net.wdc.core.world.section.SectionAir;
import net.wdc.core.world.section.SliceScan;
import net.wdc.core.world.section.Tier1State;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.voxel.IntCounts;
import net.wdc.core.world.voxel.TallySink;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Arrays;

public final class LiveScan {

    @FunctionalInterface
    public interface Visitor {
        boolean visit(int x, int y, int z, int stateId);
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final boolean[] hit = new boolean[256];
        final int[] row = new int[16];
        final PalettedAccess access = new PalettedAccess();
        final Emitter emitter = new Emitter();
        boolean busy;
    }

    private static final class Emitter implements SliceScan.Sink {
        int[] ids;
        Visitor visitor;
        int baseX;
        int baseY;
        int baseZ;
        int minX;
        int maxX;
        int minY;
        int maxY;
        int minZ;
        int maxZ;
        int visited;

        @Override
        public boolean cell(int cell, int slot) {
            int x = cell & 15;
            int z = (cell >> 4) & 15;
            int y = cell >> 8;
            if (x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) return true;
            visited++;
            int id = slot < ids.length ? ids[slot] : GlobalBlockStateRegistry.NULL_ID;
            return visitor.visit(baseX + x, baseY + y, baseZ + z, id);
        }
    }

    private LiveScan() {}

    private static Scratch scratch() {
        Scratch shared = SCRATCH.get();
        return shared.busy ? new Scratch() : shared;
    }

    private static int[] paletteIds(PalettedAccess view, LiveStates states) {
        int size = view.paletteSize();
        int[] ids = new int[Math.max(size, 1)];
        for (int i = 0; i < size; i++) ids[i] = states.idOf(view.valueFor(i));
        return ids;
    }

    private static PalettedAccess directView(LevelChunkSection section, Scratch scratch) {
        PalettedAccess view = scratch.access;
        view.refresh(section.getStates());
        return view;
    }

    public static int idAtIndex(LevelChunkSection section, int index) {
        LiveStates states = LiveStates.get();
        if (section instanceof WDCSectionHolder holder) {
            WDCSectionAttachment attachment = holder.wdc$attachment();
            if (attachment != null && attachment.owner != null) {
                Tier1State state = LiveSection.stateOf(attachment);
                if (state != null && state.stamp == states.stamp() && PalettedAccess.dataOf(section.getStates()) == state.data) {
                    int id = state.idAt(index);
                    if (id != Tier1State.STALE) return id;
                    if (!state.isUsable()) return states.idOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
                }
                return LiveSection.coldId(section, attachment, index, states);
            }
        }
        return states.idOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
    }

    public static int tokenAtIndex(LevelChunkSection section, int index) {
        LiveStates states = LiveStates.get();
        if (section instanceof WDCSectionHolder holder) {
            WDCSectionAttachment attachment = holder.wdc$attachment();
            if (attachment != null && attachment.owner != null) {
                Tier1State state = LiveSection.stateOf(attachment);
                if (state != null && state.stamp == states.stamp() && PalettedAccess.dataOf(section.getStates()) == state.data) {
                    int token = state.tokenAt(index);
                    if (token != Tier1State.STALE) return token;
                    if (!state.isUsable()) return states.tokenOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
                }
                return LiveSection.coldToken(section, attachment, index, states);
            }
        }
        return states.tokenOf(section.getBlockState(index & 15, index >> 8, (index >> 4) & 15));
    }

    public static int stateIdAt(LevelChunkSection section, int localX, int localY, int localZ) {
        return idAtIndex(section, (localY << 8) | (localZ << 4) | localX);
    }

    public static boolean has(LevelChunkSection section, BlockMatcher matcher) {
        return count(section, matcher, true) > 0;
    }

    public static int count(LevelChunkSection section, BlockMatcher matcher) {
        return count(section, matcher, false);
    }

    private static int count(LevelChunkSection section, BlockMatcher matcher, boolean stopAtFirst) {
        if (matcher.isNone()) return 0;
        LiveStates states = LiveStates.get();
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            Tier1State state = LiveSection.warm(section, attachment, states);
            if (state != null && state.isUsable()) return countWarm(state, matcher.view(), stopAtFirst);
        }
        return countDirect(section, states, matcher.view(), stopAtFirst);
    }

    private static int countWarm(Tier1State state, BlockMatcher.View verdicts, boolean stopAtFirst) {
        if (state.isUniform()) return verdicts.test(state.uniformId) ? PalettedAccess.CELLS : 0;
        int[] ids = state.ids;
        int[] counts = state.counts;
        int total = 0;
        for (int i = 0; i < ids.length && i < counts.length; i++) {
            if (counts[i] > 0 && verdicts.test(ids[i])) {
                total += counts[i];
                if (stopAtFirst) return total;
            }
        }
        return total;
    }

    private static int countDirect(LevelChunkSection section, LiveStates states, BlockMatcher.View verdicts, boolean stopAtFirst) {
        Scratch scratch = scratch();
        PalettedAccess view = directView(section, scratch);
        switch (view.kind()) {
            case PalettedAccess.KIND_SINGLE:
                return verdicts.test(states.idOf(view.valueFor(0))) ? PalettedAccess.CELLS : 0;
            case PalettedAccess.KIND_INDIRECT:
                return scanCount(view, paletteIds(view, states), view.paletteSize(), verdicts, scratch);
            case PalettedAccess.KIND_GLOBAL:
                return globalCount(view, states, verdicts, stopAtFirst);
            default:
                return fallbackCount(section, states, verdicts, stopAtFirst);
        }
    }

    private static int scanCount(PalettedAccess view, int[] ids, int size, BlockMatcher.View verdicts, Scratch scratch) {
        boolean[] hit = scratch.hit;
        boolean any = false;
        for (int i = 0; i < size; i++) {
            hit[i] = verdicts.test(ids[i]);
            any |= hit[i];
        }
        for (int i = size; i < hit.length; i++) hit[i] = false;
        if (!any) return 0;
        int total = 0;
        int[] row = scratch.row;
        for (int start = 0; start < PalettedAccess.CELLS; start += 16) {
            view.unpackRange(start, 16, row);
            for (int i = 0; i < 16; i++) if (hit[row[i]]) total++;
        }
        return total;
    }

    private static int globalCount(PalettedAccess view, LiveStates states, BlockMatcher.View verdicts, boolean stopAtFirst) {
        int total = 0;
        for (int index = 0; index < PalettedAccess.CELLS; index++) {
            int id = states.idOfVanilla(view.rawAt(index));
            if (verdicts.test(id)) {
                total++;
                if (stopAtFirst) return total;
            }
        }
        return total;
    }

    private static int fallbackCount(LevelChunkSection section, LiveStates states, BlockMatcher.View verdicts, boolean stopAtFirst) {
        int total = 0;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (verdicts.test(states.idOf(section.getBlockState(x, y, z)))) {
                        total++;
                        if (stopAtFirst) return total;
                    }
                }
            }
        }
        return total;
    }

    public static int visit(LevelChunkSection section, BlockMatcher matcher, int baseX, int baseY, int baseZ,
                            int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        if (matcher.isNone()) return 0;
        LiveStates states = LiveStates.get();
        BlockMatcher.View verdicts = matcher.view();
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            Tier1State state = LiveSection.warm(section, attachment, states);
            if (state != null && state.isUniform()) {
                return visitUniform(state.uniformId, verdicts, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
            }
            if (state != null && state.isPacked()) {
                return visitPacked(state, verdicts, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
            }
        }
        return visitDirect(section, states, verdicts, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
    }

    private static int visitUniform(int id, BlockMatcher.View verdicts, int baseX, int baseY, int baseZ,
                                    int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        if (!verdicts.test(id)) return 0;
        int visited = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    visited++;
                    if (!visitor.visit(baseX + x, baseY + y, baseZ + z, id)) return -visited;
                }
            }
        }
        return visited;
    }

    private static long yWindow(int minY, int maxY) {
        int low = minY * 4;
        int high = maxY * 4 + 3;
        long upper = high >= 63 ? -1L : (1L << (high + 1)) - 1L;
        return (-1L << low) & upper;
    }

    private static int visitPacked(Tier1State state, BlockMatcher.View verdicts,
                                   int baseX, int baseY, int baseZ, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        int[] ids = state.ids;
        int[] counts = state.counts;
        Scratch shared = SCRATCH.get();
        boolean nested = shared.busy;
        Scratch scratch = nested ? new Scratch() : shared;
        shared.busy = true;
        try {
            boolean[] hit = scratch.hit;
            Arrays.fill(hit, false);
            int total = 0;
            for (int slot = 0; slot < ids.length && slot < counts.length; slot++) {
                if (counts[slot] > 0 && verdicts.test(ids[slot])) {
                    hit[slot] = true;
                    total += counts[slot];
                }
            }
            if (total == 0) return 0;
            return streamPacked(state, scratch, total, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
        } finally {
            if (!nested) shared.busy = false;
        }
    }

    private static int streamPacked(Tier1State state, Scratch scratch, int total, int baseX, int baseY, int baseZ,
                                    int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        boolean[] hit = scratch.hit;
        int[] counts = state.counts;
        long[] masks = state.sliceMasks;
        int limit = Math.min(state.ids.length, counts.length);
        int hitCount = 0;
        int first = -1;
        long active = 0L;
        for (int slot = 0; slot < limit; slot++) {
            if (!hit[slot]) continue;
            hitCount++;
            if (first < 0) first = slot;
            active |= masks == null ? -1L : masks[slot];
        }
        if (hitCount == 0) return 0;
        active &= yWindow(minY, maxY);
        if (active == 0L) return 0;
        Emitter emitter = scratch.emitter;
        emitter.ids = state.ids;
        emitter.visitor = visitor;
        emitter.baseX = baseX;
        emitter.baseY = baseY;
        emitter.baseZ = baseZ;
        emitter.minX = minX;
        emitter.maxX = maxX;
        emitter.minY = minY;
        emitter.maxY = maxY;
        emitter.minZ = minZ;
        emitter.maxZ = maxZ;
        emitter.visited = 0;
        boolean done = SliceScan.stream(state.raw, state.bits, hit, hitCount, first, active, total, emitter);
        int visited = emitter.visited;
        emitter.visitor = null;
        emitter.ids = null;
        return done ? visited : -visited;
    }

    public static boolean hasAir(LevelChunkSection section) {
        return countAir(section, true) > 0;
    }

    public static int countAir(LevelChunkSection section) {
        return countAir(section, false);
    }

    private static int countAir(LevelChunkSection section, boolean stopAtFirst) {
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            int air = SectionAir.count(LiveSection.warm(section, attachment, LiveStates.get()));
            if (air != SectionAir.UNKNOWN) return air;
        }
        return count(section, BlockMatchers.AIR, stopAtFirst);
    }

    public static int visitAir(LevelChunkSection section, int baseX, int baseY, int baseZ,
                               int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            Tier1State state = LiveSection.warm(section, attachment, LiveStates.get());
            if (state != null && state.isUniform()) {
                if (!BlockToken.isAir(state.uniformToken)) return 0;
                return visitUniformAll(state.uniformId, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
            }
            if (state != null && state.isPacked()) {
                Scratch shared = SCRATCH.get();
                boolean nested = shared.busy;
                Scratch scratch = nested ? new Scratch() : shared;
                shared.busy = true;
                try {
                    int total = SectionAir.mark(state, scratch.hit);
                    if (total == 0) return 0;
                    if (total != SectionAir.UNKNOWN) {
                        return streamPacked(state, scratch, total, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
                    }
                } finally {
                    if (!nested) shared.busy = false;
                }
            }
        }
        return visit(section, BlockMatchers.AIR, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
    }

    private static int visitUniformAll(int id, int baseX, int baseY, int baseZ,
                                       int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        int visited = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    visited++;
                    if (!visitor.visit(baseX + x, baseY + y, baseZ + z, id)) return -visited;
                }
            }
        }
        return visited;
    }

    private static int visitDirect(LevelChunkSection section, LiveStates states, BlockMatcher.View verdicts, int baseX, int baseY, int baseZ,
                                   int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        Scratch shared = SCRATCH.get();
        boolean nested = shared.busy;
        Scratch scratch = nested ? new Scratch() : shared;
        shared.busy = true;
        try {
            return visitDirect(section, states, verdicts, scratch, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
        } finally {
            if (!nested) shared.busy = false;
        }
    }

    private static int visitDirect(LevelChunkSection section, LiveStates states, BlockMatcher.View verdicts, Scratch scratch, int baseX, int baseY, int baseZ,
                                   int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Visitor visitor) {
        PalettedAccess view = scratch.access;
        int kind = view.refresh(section.getStates());
        int visited = 0;
        switch (kind) {
            case PalettedAccess.KIND_SINGLE:
                return visitUniform(states.idOf(view.valueFor(0)), verdicts, baseX, baseY, baseZ, minX, maxX, minY, maxY, minZ, maxZ, visitor);
            case PalettedAccess.KIND_INDIRECT: {
                int[] ids = paletteIds(view, states);
                int size = view.paletteSize();
                boolean[] hit = scratch.hit;
                Arrays.fill(hit, false);
                boolean any = false;
                for (int i = 0; i < size; i++) {
                    hit[i] = verdicts.test(ids[i]);
                    any |= hit[i];
                }
                if (!any) return 0;
                int[] row = scratch.row;
                int width = maxX - minX + 1;
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        view.unpackRange((y << 8) | (z << 4) | minX, width, row);
                        for (int i = 0; i < width; i++) {
                            int palette = row[i];
                            if (!hit[palette]) continue;
                            visited++;
                            if (!visitor.visit(baseX + minX + i, baseY + y, baseZ + z, ids[palette])) return -visited;
                        }
                    }
                }
                return visited;
            }
            case PalettedAccess.KIND_GLOBAL: {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        for (int x = minX; x <= maxX; x++) {
                            int id = states.idOfVanilla(view.rawAt((y << 8) | (z << 4) | x));
                            if (!verdicts.test(id)) continue;
                            visited++;
                            if (!visitor.visit(baseX + x, baseY + y, baseZ + z, id)) return -visited;
                        }
                    }
                }
                return visited;
            }
            default: {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        for (int x = minX; x <= maxX; x++) {
                            BlockState state = section.getBlockState(x, y, z);
                            int id = states.idOf(state);
                            if (!verdicts.test(id)) continue;
                            visited++;
                            if (!visitor.visit(baseX + x, baseY + y, baseZ + z, id)) return -visited;
                        }
                    }
                }
                return visited;
            }
        }
    }

    public static int visit(LevelChunkSection section, BlockMatcher matcher, int baseX, int baseY, int baseZ, Visitor visitor) {
        return visit(section, matcher, baseX, baseY, baseZ, 0, 15, 0, 15, 0, 15, visitor);
    }

    public static void materialCounts(LevelChunkSection section, int[] byOrdinal) {
        LiveStates states = LiveStates.get();
        GlobalBlockStateRegistry registry = states.registry();
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            Tier1State state = LiveSection.warm(section, attachment, states);
            if (state != null && state.isUniform()) {
                byOrdinal[registry.materialTagOf(state.uniformId).material().ordinal()] += PalettedAccess.CELLS;
                return;
            }
            if (state != null && state.isPacked()) {
                for (int i = 0; i < state.ids.length && i < state.counts.length; i++) {
                    if (state.counts[i] > 0) byOrdinal[registry.materialTagOf(state.ids[i]).material().ordinal()] += state.counts[i];
                }
                return;
            }
        }
        Scratch scratch = scratch();
        PalettedAccess view = directView(section, scratch);
        switch (view.kind()) {
            case PalettedAccess.KIND_SINGLE:
                byOrdinal[registry.materialTagOf(states.idOf(view.valueFor(0))).material().ordinal()] += PalettedAccess.CELLS;
                return;
            case PalettedAccess.KIND_INDIRECT: {
                int[] ids = paletteIds(view, states);
                int[] row = scratch.row;
                for (int start = 0; start < PalettedAccess.CELLS; start += 16) {
                    view.unpackRange(start, 16, row);
                    for (int i = 0; i < 16; i++) byOrdinal[registry.materialTagOf(ids[row[i]]).material().ordinal()]++;
                }
                return;
            }
            case PalettedAccess.KIND_GLOBAL:
                for (int index = 0; index < PalettedAccess.CELLS; index++) {
                    byOrdinal[registry.materialTagOf(states.idOfVanilla(view.rawAt(index))).material().ordinal()]++;
                }
                return;
            default:
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            byOrdinal[registry.materialTagOf(states.idOf(section.getBlockState(x, y, z))).material().ordinal()]++;
                        }
                    }
                }
        }
    }

    private static void drain(IntCounts counts, TallySink sink) {
        int distinct = counts.size();
        int[] ids = new int[distinct];
        int[] amounts = new int[distinct];
        counts.copyTo(ids, amounts);
        for (int i = 0; i < distinct; i++) sink.add(ids[i], amounts[i]);
    }

    public static void tally(LevelChunkSection section, TallySink sink) {
        LiveStates states = LiveStates.get();
        WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
        if (attachment != null) {
            Tier1State state = LiveSection.warm(section, attachment, states);
            if (state != null && state.isUniform()) {
                sink.add(state.uniformId, PalettedAccess.CELLS);
                return;
            }
            if (state != null && state.isPacked()) {
                for (int i = 0; i < state.ids.length && i < state.counts.length; i++) if (state.counts[i] > 0) sink.add(state.ids[i], state.counts[i]);
                return;
            }
        }
        Scratch scratch = scratch();
        PalettedAccess view = directView(section, scratch);
        switch (view.kind()) {
            case PalettedAccess.KIND_SINGLE:
                sink.add(states.idOf(view.valueFor(0)), PalettedAccess.CELLS);
                return;
            case PalettedAccess.KIND_INDIRECT: {
                int[] ids = paletteIds(view, states);
                int size = view.paletteSize();
                int[] amounts = new int[Math.max(size, 1)];
                int[] row = scratch.row;
                for (int start = 0; start < PalettedAccess.CELLS; start += 16) {
                    view.unpackRange(start, 16, row);
                    for (int i = 0; i < 16; i++) amounts[row[i]]++;
                }
                for (int i = 0; i < size; i++) if (amounts[i] > 0) sink.add(ids[i], amounts[i]);
                return;
            }
            case PalettedAccess.KIND_GLOBAL: {
                IntCounts counts = new IntCounts();
                for (int index = 0; index < PalettedAccess.CELLS; index++) counts.increment(states.idOfVanilla(view.rawAt(index)));
                drain(counts, sink);
                return;
            }
            default: {
                IntCounts counts = new IntCounts();
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) counts.increment(states.idOf(section.getBlockState(x, y, z)));
                    }
                }
                drain(counts, sink);
            }
        }
    }
}
