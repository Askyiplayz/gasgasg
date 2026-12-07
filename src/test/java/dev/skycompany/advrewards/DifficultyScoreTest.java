package dev.skycompany.advrewards;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DifficultyScoreTest {
    @Test void exactTierBoundaries() {
        assertEquals(0, DifficultyScore.tierIndex(0));
        assertEquals(0, DifficultyScore.tierIndex(4));
        assertEquals(1, DifficultyScore.tierIndex(5));
        assertEquals(1, DifficultyScore.tierIndex(9));
        assertEquals(2, DifficultyScore.tierIndex(10));
        assertEquals(2, DifficultyScore.tierIndex(15));
        assertEquals(3, DifficultyScore.tierIndex(16));
        assertEquals(3, DifficultyScore.tierIndex(23));
        assertEquals(4, DifficultyScore.tierIndex(24));
    }
    @Test void negativeInputsCannotSubtractDifficulty() {
        assertEquals(0, DifficultyScore.score(-4, -3, -5, -2));
    }
    @Test void structuralContributionsAreCapped() {
        assertEquals(16, DifficultyScore.score(1000, 1000, 0, 0));
    }
    @Test void predicatesAndRequirementsMatter() {
        int simple = DifficultyScore.score(1, 1, 0, 0);
        int demanding = DifficultyScore.score(6, 1, 7, 9);
        assertTrue(demanding > simple);
        assertEquals(3, DifficultyScore.tierIndex(demanding));
        assertEquals(4, DifficultyScore.tierIndex(DifficultyScore.score(1, 3, 0, 22)));
    }
}
