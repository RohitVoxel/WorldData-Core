package net.wdc.core.api.spatial;

public final class AuraResult {

    public double score;
    public int counted;
    public int[] ruleCounts = new int[0];
    public double[] ruleScores = new double[0];
    public int loadedColumns;
    public int unloadedColumns;

    public void reset(int rules) {
        score = 0.0;
        counted = 0;
        if (ruleCounts.length != rules) {
            ruleCounts = new int[rules];
            ruleScores = new double[rules];
        } else {
            java.util.Arrays.fill(ruleCounts, 0);
            java.util.Arrays.fill(ruleScores, 0.0);
        }
        loadedColumns = 0;
        unloadedColumns = 0;
    }
}
