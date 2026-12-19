package net.wdc.core.world.voxel;

import java.util.function.IntPredicate;

@FunctionalInterface
public interface StateTest extends IntPredicate {

    boolean test(int stateId);

    default Object handle() {
        return null;
    }

    static StateTest of(IntPredicate predicate) {
        if (predicate == null) throw new IllegalArgumentException("predicate must not be null");
        return predicate::test;
    }

    static StateTest not(StateTest test) {
        return id -> !test.test(id);
    }

    static StateTest except(StateTest base, StateTest excluded) {
        return id -> base.test(id) && !excluded.test(id);
    }

    static StateTest either(StateTest first, StateTest second) {
        return id -> first.test(id) || second.test(id);
    }
}
