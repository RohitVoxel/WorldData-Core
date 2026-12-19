package net.wdc.core.world.live;

import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class LiveSnapshots {

    private LiveSnapshots() {}

    public static WDCChunkSnapshot capture(WDCChunkAttachment owner) {
        LevelChunkSection[] sections = owner.sections;
        if (sections == null || owner.unloaded) return null;
        LiveStates states = LiveStates.get();
        GlobalBlockStateRegistry registry = states.registry();
        PalettedAccess view = new PalettedAccess();
        int[] cells = null;
        WDCChunkSnapshot.Section[] captured = new WDCChunkSnapshot.Section[sections.length];
        for (int slot = 0; slot < sections.length; slot++) {
            LevelChunkSection section = sections[slot];
            if (section == null || section.hasOnlyAir()) continue;
            int kind = view.refresh(section.getStates());
            if (kind == PalettedAccess.KIND_SINGLE) {
                captured[slot] = WDCChunkSnapshot.Section.single(states.idOf(view.valueFor(0)));
            } else if (kind == PalettedAccess.KIND_INDIRECT) {
                int size = view.paletteSize();
                int[] palette = new int[Math.max(size, 1)];
                for (int i = 0; i < size; i++) {
                    net.minecraft.world.level.block.state.BlockState state = view.valueFor(i);
                    palette[i] = state == null ? WDCChunkSnapshot.NULL_STATE : states.idOf(state);
                }
                captured[slot] = WDCChunkSnapshot.Section.packed(view.bits(), view.rawWords(), palette);
            } else {
                if (cells == null) cells = new int[PalettedAccess.CELLS];
                fillDense(section, view, kind, states, cells);
                captured[slot] = WDCChunkSnapshot.Section.dense(cells);
            }
        }
        ColumnHeights heights = owner.columnHeights != null && !owner.heightsDirty && owner.columnHeights.matches(registry)
                ? owner.columnHeights.copy() : null;
        return new WDCChunkSnapshot(owner.chunkX, owner.chunkZ, owner.minSectionY, owner.chunkVersion, registry.defaultAirId(), captured, heights);
    }

    private static void fillDense(LevelChunkSection section, PalettedAccess view, int kind, LiveStates states, int[] cells) {
        if (kind == PalettedAccess.KIND_GLOBAL) {
            view.unpackRange(0, PalettedAccess.CELLS, cells);
            for (int i = 0; i < PalettedAccess.CELLS; i++) cells[i] = states.idOfVanilla(cells[i]);
            return;
        }
        for (int i = 0; i < PalettedAccess.CELLS; i++) {
            cells[i] = states.idOf(section.getBlockState(i & 15, i >> 8, (i >> 4) & 15));
        }
    }
}
