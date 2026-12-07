package dev.skycompany.advrewards;

/** Pure helper kept independent of the Minecraft runtime for unit tests. */
public final class DifficultyScore {
    private DifficultyScore() {}
    public static int score(int requiredGroups, int depth, int frame, int predicateEffort) {
        return Math.max(0, Math.min(8, depth)) + Math.min(8, Math.max(0, requiredGroups - 1))
            + Math.max(0, frame) + Math.max(0, predicateEffort);
    }
    public static int tierIndex(int score) {
        return score >= 24 ? 4 : score >= 16 ? 3 : score >= 10 ? 2 : score >= 5 ? 1 : 0;
    }
}
