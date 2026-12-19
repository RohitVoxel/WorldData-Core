package net.wdc.core.api.acoustics;

public final class MaterialWeights {

    public static final int STONE = 0;
    public static final int WOOD = 1;
    public static final int SOFT = 2;
    public static final int WATER = 3;
    public static final int GLASS = 4;
    public static final int CLASSES = 5;

    public static final MaterialWeights DEFAULT = uniform(1.0);

    private final double[] weights;

    private MaterialWeights(double[] weights) {
        this.weights = weights;
    }

    public static MaterialWeights uniform(double weight) {
        return of(weight, weight, weight, weight, weight);
    }

    public static MaterialWeights of(double stone, double wood, double soft, double water, double glass) {
        double[] values = {stone, wood, soft, water, glass};
        for (double value : values) {
            if (Double.isNaN(value) || Double.isInfinite(value) || value < 0.0) throw new IllegalArgumentException("weights must be finite and not negative but one was " + value);
        }
        return new MaterialWeights(values);
    }

    public double weight(int materialClass) {
        return materialClass < 0 || materialClass >= CLASSES ? weights[STONE] : weights[materialClass];
    }
}
