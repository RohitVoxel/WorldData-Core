package net.wdc.core.world.live;

import net.wdc.core.api.request.WDCSide;

public interface TagResolver {

    TagResolver NONE = new TagResolver() {
        @Override
        public boolean ready() {
            return false;
        }

        @Override
        public boolean contains(String tagId, String blockId, WDCSide side) {
            return false;
        }
    };

    boolean ready();

    boolean contains(String tagId, String blockId, WDCSide side);

    final class Holder {
        private static volatile TagResolver current = NONE;

        private Holder() {}

        public static TagResolver get() {
            return current;
        }

        public static void install(TagResolver resolver) {
            current = resolver == null ? NONE : resolver;
        }
    }
}
