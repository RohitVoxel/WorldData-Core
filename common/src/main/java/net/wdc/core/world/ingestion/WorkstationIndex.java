package net.wdc.core.world.ingestion;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.state.BlockState;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.world.live.LiveStates;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class WorkstationIndex {

    public record Site(String professionId, String poiTypeId) {}

    private static volatile WorkstationIndex cached;

    private final LiveStates states;
    private final Int2ObjectOpenHashMap<Site> sites;
    private final BlockMatcher matcher;

    private WorkstationIndex(LiveStates states, Int2ObjectOpenHashMap<Site> sites) {
        this.states = states;
        this.sites = sites;
        this.matcher = BlockMatcher.ofStateIds(sites.keySet().toIntArray());
    }

    public static WorkstationIndex get() {
        LiveStates states = LiveStates.get();
        WorkstationIndex local = cached;
        if (local != null && local.states == states) return local;
        local = build(states);
        cached = local;
        return local;
    }

    public static void reset() {
        cached = null;
    }

    private static WorkstationIndex build(LiveStates states) {
        Int2ObjectOpenHashMap<Site> sites = new Int2ObjectOpenHashMap<>();
        List<Holder.Reference<PoiType>> pois = new ArrayList<>(BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().toList());
        for (VillagerProfession profession : BuiltInRegistries.VILLAGER_PROFESSION) {
            ResourceLocation professionKey = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
            if (professionKey == null || "minecraft:none".equals(professionKey.toString())) continue;
            for (Holder.Reference<PoiType> poi : pois) {
                if (!profession.acquirableJobSite().test(poi)) continue;
                Set<BlockState> matching = poi.value().matchingStates();
                for (BlockState state : matching) {
                    int id = states.idOf(state);
                    if (!sites.containsKey(id)) sites.put(id, new Site(professionKey.toString(), poi.key().location().toString()));
                }
            }
        }
        return new WorkstationIndex(states, sites);
    }

    public BlockMatcher matcher() {
        return matcher;
    }

    public Site siteOf(int stateId) {
        return sites.get(stateId);
    }

    public int size() {
        return sites.size();
    }
}
