package net.wdc.core.world.live;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LiveTracker {

    private static final ReferenceQueue<WDCChunkAttachment> QUEUE = new ReferenceQueue<>();
    private static final Set<Ref> LIVE = ConcurrentHashMap.newKeySet();

    private LiveTracker() {}

    static final class Ref extends WeakReference<WDCChunkAttachment> {

        final int sections;
        private final AtomicBoolean released = new AtomicBoolean();

        Ref(WDCChunkAttachment owner, int sections) {
            super(owner, QUEUE);
            this.sections = sections;
        }
    }

    static Ref track(WDCChunkAttachment owner, int sections) {
        drain();
        Ref ref = new Ref(owner, sections);
        LIVE.add(ref);
        LiveStats.chunkBound(sections);
        return ref;
    }

    static boolean release(Ref ref) {
        if (ref == null || !ref.released.compareAndSet(false, true)) return false;
        LIVE.remove(ref);
        LiveStats.chunkUnbound(ref.sections);
        return true;
    }

    static void drain() {
        Reference<? extends WDCChunkAttachment> collected;
        while ((collected = QUEUE.poll()) != null) release((Ref) collected);
    }

    static int tracked() {
        return LIVE.size();
    }

    static void clearForTests() {
        LIVE.clear();
        while (QUEUE.poll() != null) {
            continue;
        }
    }
}
