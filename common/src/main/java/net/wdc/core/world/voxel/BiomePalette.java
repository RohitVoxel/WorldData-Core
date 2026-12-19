package net.wdc.core.world.voxel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class BiomePalette {

    private final List<String> ids = new ArrayList<>();
    private final Map<String, Integer> byId = new HashMap<>();
    private final IdentityHashMap<Object, Integer> byKey = new IdentityHashMap<>();

    public int find(Object key) {
        Integer found = byKey.get(key);
        return found == null ? -1 : found;
    }

    public int add(Object key, String id) {
        int index = indexOf(id);
        if (key != null) byKey.put(key, index);
        return index;
    }

    public int indexOf(String id) {
        Integer found = byId.get(id);
        if (found != null) return found;
        int index = ids.size();
        ids.add(id);
        byId.put(id, index);
        return index;
    }

    public int size() {
        return ids.size();
    }

    public String id(int index) {
        return index < 0 || index >= ids.size() ? null : ids.get(index);
    }
}
