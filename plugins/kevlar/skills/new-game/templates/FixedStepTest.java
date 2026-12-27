package com.example.game.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FixedStepTest {

    private static final float STEP = 1 / 60f;

    @ParameterizedTest
    @ValueSource(ints = {30, 60, 144})
    void advance_runsTheSameNumberOfStepsAtAnyFrameRate(int framesPerSecond) {
        var clock = new FixedStep(STEP);
        int steps = 0;
        for (int frame = 0; frame < framesPerSecond; frame++) {
            steps += clock.advance(1f / framesPerSecond);
        }
        // The last step can be missing by a rounding error.
        assertEquals(60, steps, 1);
    }

    @Test
    void advance_limitsALongFrame() {
        assertEquals(15, new FixedStep(STEP).advance(10), 1);
    }

    @Test
    void alpha_isThePartOfTheNextStep() {
        var clock = new FixedStep(0.5f);
        assertEquals(0, clock.advance(0.125f));
        assertEquals(0.25f, clock.alpha(), 0.001f);
    }
}
