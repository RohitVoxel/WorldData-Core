package net.wdc.core.api.spatial;

import net.wdc.core.api.request.BlockMatcher;

import java.util.ArrayList;
import java.util.List;

public final class AuraRules {

    private final BlockMatcher[] matchers;
    private final double[] weights;
    private final AuraFalloff falloff;
    private final BlockMatcher union;

    private AuraRules(BlockMatcher[] matchers, double[] weights, AuraFalloff falloff) {
        this.matchers = matchers;
        this.weights = weights;
        this.falloff = falloff;
        BlockMatcher any = BlockMatcher.none();
        for (BlockMatcher matcher : matchers) any = any.or(matcher);
        this.union = any;
    }

    public static Builder builder() {
        return new Builder();
    }

    public int size() {
        return matchers.length;
    }

    public BlockMatcher matcher(int rule) {
        return matchers[rule];
    }

    public double weight(int rule) {
        return weights[rule];
    }

    public AuraFalloff falloff() {
        return falloff;
    }

    public BlockMatcher union() {
        return union;
    }

    public static final class Builder {
        private final List<BlockMatcher> matchers = new ArrayList<>();
        private final List<Double> weights = new ArrayList<>();
        private AuraFalloff falloff = AuraFalloff.NONE;

        public Builder add(BlockMatcher matcher, double weight) {
            if (matcher == null) throw new IllegalArgumentException("matcher must not be null");
            if (Double.isNaN(weight) || Double.isInfinite(weight)) throw new IllegalArgumentException("weight must be finite");
            matchers.add(matcher);
            weights.add(weight);
            return this;
        }

        public Builder falloff(AuraFalloff falloff) {
            if (falloff == null) throw new IllegalArgumentException("falloff must not be null");
            this.falloff = falloff;
            return this;
        }

        public AuraRules build() {
            if (matchers.isEmpty()) throw new IllegalArgumentException("at least one rule is needed");
            double[] w = new double[weights.size()];
            for (int i = 0; i < w.length; i++) w[i] = weights.get(i);
            return new AuraRules(matchers.toArray(new BlockMatcher[0]), w, falloff);
        }
    }
}
