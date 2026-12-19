package net.wdc.core.api.spatial;

import net.wdc.core.api.request.WDCMaterial;
import net.wdc.core.world.material.WDCMaterialTag;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WDCMaterialTally {

    public String[] blockIds = new String[0];
    public int[] blockCounts = new int[0];
    public int blocks;
    public long total;
    public long counted;
    public int[] materialCounts = new int[WDCMaterial.values().length];
    public int loadedColumns;
    public int unloadedColumns;

    public void reset() {
        blockIds = new String[0];
        blockCounts = new int[0];
        blocks = 0;
        total = 0L;
        counted = 0L;
        materialCounts = new int[WDCMaterial.values().length];
        loadedColumns = 0;
        unloadedColumns = 0;
    }

    public int countOf(String blockId) {
        for (int i = 0; i < blocks; i++) if (blockIds[i].equals(blockId)) return blockCounts[i];
        return 0;
    }

    public int materialCount(WDCMaterial material) {
        return materialCounts[material.ordinal()];
    }

    public static void fill(WDCComposition composition, GlobalBlockStateRegistry registry, boolean includeAir, WDCMaterialTally out) {
        out.reset();
        out.total = composition.total;
        out.loadedColumns = composition.loadedColumns;
        out.unloadedColumns = composition.unloadedColumns;
        Map<String, Integer> byBlock = new HashMap<>();
        long counted = 0L;
        for (int i = 0; i < composition.distinct; i++) {
            int id = composition.stateIds[i];
            int count = composition.counts[i];
            if (id < 0 || id >= registry.size()) continue;
            boolean air = BlockToken.isAir(registry.tokenOf(id));
            if (air && !includeAir) continue;
            counted += count;
            byBlock.merge(registry.keyOf(id).blockId(), count, Integer::sum);
            WDCMaterialTag tag = registry.materialTagOf(id);
            WDCMaterial material = WDCMaterial.valueOf(tag.material().name());
            out.materialCounts[material.ordinal()] += count;
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(byBlock.entrySet());
        entries.sort((a, b) -> {
            int byCount = Integer.compare(b.getValue(), a.getValue());
            return byCount != 0 ? byCount : a.getKey().compareTo(b.getKey());
        });
        out.blocks = entries.size();
        out.blockIds = new String[entries.size()];
        out.blockCounts = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            out.blockIds[i] = entries.get(i).getKey();
            out.blockCounts[i] = entries.get(i).getValue();
        }
        out.counted = counted;
    }
}
