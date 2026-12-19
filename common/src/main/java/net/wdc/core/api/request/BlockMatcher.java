package net.wdc.core.api.request;

import net.wdc.core.world.live.LiveStates;
import net.wdc.core.world.live.TagEpochs;
import net.wdc.core.world.live.TagResolver;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.StateTags;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;

public final class BlockMatcher {

    @FunctionalInterface
    interface Recipe {
        boolean test(GlobalBlockStateRegistry registry, int id);
    }

    public static final class View {
        long[] words;
        int evaluated;
        int epoch;
        private final BlockMatcher owner;

        View(BlockMatcher owner, long[] words, int evaluated, int epoch) {
            this.owner = owner;
            this.words = words;
            this.evaluated = evaluated;
            this.epoch = epoch;
        }

        public boolean test(int id) {
            if (id >= 0 && id < evaluated) return (words[id >>> 6] >>> (id & 63) & 1L) != 0L;
            return owner.matches(id);
        }
    }

    private static final int INTERN_LIMIT = 4096;
    private static final long[] NO_WORDS = new long[0];

    private final GlobalBlockStateRegistry registry;
    private final Recipe recipe;
    private final WDCSide side;
    private final boolean dynamic;
    private final boolean none;
    private final boolean all;
    private boolean exact;
    private volatile View bits;

    private BlockMatcher(GlobalBlockStateRegistry registry, Recipe recipe, WDCSide side, boolean dynamic, boolean none, boolean all) {
        this.registry = registry;
        this.recipe = recipe;
        this.side = side;
        this.dynamic = dynamic;
        this.none = none;
        this.all = all;
        this.bits = new View(this, NO_WORDS, 0, Integer.MIN_VALUE);
    }

    private static GlobalBlockStateRegistry registry() {
        return LiveStates.get().registry();
    }

    static final class Intern {
        final ConcurrentHashMap<String, BlockMatcher> serverTags = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, BlockMatcher> clientTags = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, BlockMatcher> blocks = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, BlockMatcher> misc = new ConcurrentHashMap<>();
        final BlockMatcher[] materials = new BlockMatcher[WDCMaterial.values().length];
        final BlockMatcher[] stateTags = new BlockMatcher[WDCStateTag.values().length];
    }

    static Intern table(GlobalBlockStateRegistry registry) {
        Object existing = registry.internTable();
        if (existing != null) return (Intern) existing;
        synchronized (registry) {
            existing = registry.internTable();
            if (existing == null) {
                existing = new Intern();
                registry.setInternTable(existing);
            }
            return (Intern) existing;
        }
    }

    private static BlockMatcher intern(ConcurrentHashMap<String, BlockMatcher> map, String key, java.util.function.Supplier<BlockMatcher> factory) {
        BlockMatcher found = map.get(key);
        if (found != null) return found;
        if (map.size() >= INTERN_LIMIT) map.clear();
        return map.computeIfAbsent(key, k -> factory.get());
    }

    static BlockMatcher preset(String key, boolean dynamic, Recipe recipe) {
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).misc;
        BlockMatcher hit = map.get(key);
        if (hit != null) return hit;
        return intern(map, key, () -> new BlockMatcher(registry, recipe, null, dynamic, false, false));
    }

    public static BlockMatcher none() {
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).misc;
        BlockMatcher hit = map.get("none");
        if (hit != null) return hit;
        return intern(map, "none", () -> new BlockMatcher(registry, (r, id) -> false, null, false, true, false));
    }

    public static BlockMatcher all() {
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).misc;
        BlockMatcher hit = map.get("all");
        if (hit != null) return hit;
        return intern(map, "all", () -> new BlockMatcher(registry, (r, id) -> true, null, false, false, true));
    }

    public static BlockMatcher air() {
        return preset("air", true, (r, id) -> BlockToken.isAir(r.tokenOf(id)));
    }

    public static BlockMatcher solid() {
        return preset("solid", true, (r, id) -> (r.tagMaskOf(id) & StateTags.BLOCKS_MOTION) != 0
                && (r.tagMaskOf(id) & StateTags.FLUID) == 0);
    }

    public static BlockMatcher fluid() {
        return preset("fluid", true, (r, id) -> (r.tagMaskOf(id) & StateTags.FLUID) != 0
                || BlockToken.has(r.tokenOf(id), BlockToken.FLAG_HAS_FLUID));
    }

    public static BlockMatcher opaque() {
        return preset("opaque", true, (r, id) -> BlockToken.has(r.tokenOf(id), BlockToken.FLAG_OPAQUE));
    }

    public static BlockMatcher ofStateId(int stateId) {
        return ofStateIds(stateId);
    }

    private static final class Scratch {
        final int[] last = new int[4];
        int lastCount;
        long[] words = new long[64];
        BlockMatcher matcher;
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    static BlockMatcher scratchOfStateIds(int[] stateIds) {
        if (stateIds == null || stateIds.length == 0) return none();
        if (stateIds.length > 4) return ofStateIds(stateIds);
        int max = 0;
        for (int id : stateIds) {
            if (id < 0) throw new IllegalArgumentException("state ids must not be negative");
            if (id > max) max = id;
        }
        Scratch scratch = SCRATCH.get();
        long[] words = scratch.words;
        for (int i = 0; i < scratch.lastCount; i++) words[scratch.last[i] >>> 6] = 0L;
        int needed = (max >>> 6) + 1;
        if (needed > words.length) {
            words = new long[Math.max(needed, words.length * 2)];
            scratch.words = words;
        }
        for (int i = 0; i < stateIds.length; i++) {
            scratch.last[i] = stateIds[i];
            words[stateIds[i] >>> 6] |= 1L << (stateIds[i] & 63);
        }
        scratch.lastCount = stateIds.length;
        BlockMatcher matcher = scratch.matcher;
        if (matcher == null) {
            matcher = new BlockMatcher(registry(), (r, id) -> false, null, false, false, false);
            matcher.exact = true;
            scratch.matcher = matcher;
        }
        View view = matcher.bits;
        view.words = words;
        view.evaluated = max + 1;
        view.epoch = 0;
        return matcher;
    }

    public static BlockMatcher ofStateIds(int... stateIds) {
        if (stateIds == null || stateIds.length == 0) return none();
        int[] sorted = stateIds.clone();
        Arrays.sort(sorted);
        int max = sorted[sorted.length - 1];
        if (sorted[0] < 0) throw new IllegalArgumentException("state ids must not be negative");
        long[] words = new long[(max >>> 6) + 1];
        for (int id : sorted) words[id >>> 6] |= 1L << (id & 63);
        BlockMatcher matcher = new BlockMatcher(registry(), (r, id) -> id <= max && (words[id >>> 6] >>> (id & 63) & 1L) != 0L, null, false, false, false);
        matcher.exact = true;
        matcher.bits = new View(matcher, words, max + 1, 0);
        return matcher;
    }

    public static BlockMatcher ofBlock(String blockId) {
        if (blockId == null || blockId.isEmpty()) throw new IllegalArgumentException("blockId must not be null or empty");
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).blocks;
        BlockMatcher hit = map.get(blockId);
        if (hit != null) return hit;
        return intern(map, blockId, () -> new BlockMatcher(registry, (r, id) -> blockId.equals(r.keyOf(id).blockId()), null, false, false, false));
    }

    public static BlockMatcher ofProperty(String name, String... values) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("name must not be null or empty");
        if (values == null || values.length == 0) throw new IllegalArgumentException("at least one value is needed");
        java.util.TreeSet<String> sorted = new java.util.TreeSet<>(Arrays.asList(values));
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).misc;
        String key = "prop:" + name + "=" + String.join("|", sorted);
        BlockMatcher hit = map.get(key);
        if (hit != null) return hit;
        java.util.Set<String> set = java.util.Set.copyOf(sorted);
        return intern(map, key, () -> new BlockMatcher(registry, (r, id) -> {
            String value = r.keyOf(id).properties().get(name);
            return value != null && set.contains(value);
        }, null, false, false, false));
    }

    public static BlockMatcher ofPropertyAtLeast(String name, int minimum) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("name must not be null or empty");
        GlobalBlockStateRegistry registry = registry();
        ConcurrentHashMap<String, BlockMatcher> map = table(registry).misc;
        String key = "propmin:" + name + ">=" + minimum;
        BlockMatcher hit = map.get(key);
        if (hit != null) return hit;
        return intern(map, key, () -> new BlockMatcher(registry, (r, id) -> {
            String value = r.keyOf(id).properties().get(name);
            if (value == null) return false;
            try {
                return Integer.parseInt(value) >= minimum;
            } catch (NumberFormatException e) {
                return false;
            }
        }, null, false, false, false));
    }

    public static BlockMatcher ofBlocks(String... blockIds) {
        if (blockIds == null || blockIds.length == 0) return none();
        java.util.Set<String> set = new java.util.HashSet<>(Arrays.asList(blockIds));
        return new BlockMatcher(registry(), (r, id) -> set.contains(r.keyOf(id).blockId()), null, false, false, false);
    }

    public static BlockMatcher ofTag(String tagId) {
        return ofTag(tagId, WDCSide.SERVER);
    }

    public static BlockMatcher ofTag(String tagId, WDCSide side) {
        if (tagId == null || tagId.isEmpty()) throw new IllegalArgumentException("tagId must not be null or empty");
        if (side == null) throw new IllegalArgumentException("side must not be null");
        TagResolver resolver = TagResolver.Holder.get();
        if (!resolver.ready()) return none();
        GlobalBlockStateRegistry registry = registry();
        Intern table = table(registry);
        ConcurrentHashMap<String, BlockMatcher> map = side == WDCSide.CLIENT ? table.clientTags : table.serverTags;
        BlockMatcher hit = map.get(tagId);
        if (hit != null) return hit;
        return intern(map, tagId, () -> new BlockMatcher(registry,
                (r, id) -> TagResolver.Holder.get().contains(tagId, r.keyOf(id).blockId(), side), side, false, false, false));
    }

    public static BlockMatcher ofMaterial(WDCMaterial material) {
        if (material == null) throw new IllegalArgumentException("material must not be null");
        net.wdc.core.world.material.WDCMaterial internal = material.toInternal();
        GlobalBlockStateRegistry registry = registry();
        Intern table = table(registry);
        BlockMatcher found = table.materials[material.ordinal()];
        if (found != null) return found;
        synchronized (table) {
            found = table.materials[material.ordinal()];
            if (found == null) {
                found = new BlockMatcher(registry, (r, id) -> r.materialTagOf(id).material() == internal, null, true, false, false);
                table.materials[material.ordinal()] = found;
            }
            return found;
        }
    }

    public static BlockMatcher ofStateTag(WDCStateTag tag) {
        if (tag == null) throw new IllegalArgumentException("tag must not be null");
        int bit = tag.bit();
        GlobalBlockStateRegistry registry = registry();
        Intern table = table(registry);
        BlockMatcher found = table.stateTags[tag.ordinal()];
        if (found != null) return found;
        synchronized (table) {
            found = table.stateTags[tag.ordinal()];
            if (found == null) {
                found = new BlockMatcher(registry, (r, id) -> (r.tagMaskOf(id) & bit) != 0, null, true, false, false);
                table.stateTags[tag.ordinal()] = found;
            }
            return found;
        }
    }

    public static BlockMatcher ofFilter(WDCBlockFilter filter) {
        if (filter == null) throw new IllegalArgumentException("filter must not be null");
        return new BlockMatcher(registry(), (r, id) -> filter.testStateCached(id, r), null, true, false, false);
    }

    public static BlockMatcher ofPredicate(IntPredicate byStateId) {
        if (byStateId == null) throw new IllegalArgumentException("predicate must not be null");
        return new BlockMatcher(registry(), (r, id) -> byStateId.test(id), null, true, false, false);
    }

    public BlockMatcher or(BlockMatcher other) {
        if (other == null) throw new IllegalArgumentException("other must not be null");
        return new BlockMatcher(registry, (r, id) -> matches(id) || other.matches(id), mergeSide(other), true, false, false);
    }

    public BlockMatcher and(BlockMatcher other) {
        if (other == null) throw new IllegalArgumentException("other must not be null");
        return new BlockMatcher(registry, (r, id) -> matches(id) && other.matches(id), mergeSide(other), true, false, false);
    }

    public BlockMatcher except(BlockMatcher other) {
        if (other == null) throw new IllegalArgumentException("other must not be null");
        return new BlockMatcher(registry, (r, id) -> matches(id) && !other.matches(id), mergeSide(other), true, false, false);
    }

    public BlockMatcher negate() {
        return new BlockMatcher(registry, (r, id) -> !matches(id), side, true, false, false);
    }

    private WDCSide mergeSide(BlockMatcher other) {
        return side != null ? side : other.side;
    }

    public boolean isNone() {
        return none;
    }

    public boolean isAll() {
        return all;
    }

    public WDCSide side() {
        return side;
    }

    GlobalBlockStateRegistry registry0() {
        return registry;
    }

    private int epochNow() {
        int epoch = 0;
        if (dynamic) epoch += registry.tokenEpoch() * 31;
        if (side != null) epoch += TagEpochs.epoch(side) * 961 + 1;
        return epoch;
    }

    public View view() {
        View current = bits;
        if (exact || (current.evaluated >= registry.size() && current.epoch == epochNow())) return current;
        extend(registry.size());
        return bits;
    }

    public boolean matches(int stateId) {
        if (stateId < 0) return false;
        View current = bits;
        if (stateId < current.evaluated && current.epoch == epochNow()) {
            return (current.words[stateId >>> 6] >>> (stateId & 63) & 1L) != 0L;
        }
        if (exact || stateId >= registry.size()) return false;
        extend(Math.max(registry.size(), stateId + 1));
        current = bits;
        return stateId < current.evaluated && (current.words[stateId >>> 6] >>> (stateId & 63) & 1L) != 0L;
    }

    private synchronized void extend(int size) {
        int epoch = epochNow();
        View current = bits;
        int from;
        long[] words;
        int needed = (size + 63) >>> 6;
        if (current.epoch != epoch) {
            words = new long[needed];
            from = 0;
        } else if (current.evaluated >= size) {
            return;
        } else {
            words = needed == current.words.length ? current.words.clone() : Arrays.copyOf(current.words, needed);
            from = current.evaluated;
        }
        for (int id = from; id < size; id++) {
            if (recipe.test(registry, id)) words[id >>> 6] |= 1L << (id & 63);
        }
        bits = new View(this, words, size, epoch);
    }
}
