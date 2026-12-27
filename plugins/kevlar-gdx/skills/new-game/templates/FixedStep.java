package com.example.game.world;

/** Turns frames of any length into simulation steps of one fixed length. */
public final class FixedStep {

    /** Limits the work after a pause. Otherwise, a slow frame makes the next one slower. */
    private static final float LONGEST_FRAME = 0.25f;

    private final float step;
    private float rest;

    /** Creates a clock whose steps have this length in seconds. */
    public FixedStep(float step) {
        this.step = step;
    }

    /** Adds the time of a frame, and returns how many steps the simulation must run now. */
    public int advance(float delta) {
        rest += Math.min(delta, LONGEST_FRAME);
        int steps = 0;
        while (rest >= step) {
            rest -= step;
            steps++;
        }
        return steps;
    }

    /** Returns how far the drawing is between the last step and the next one, from 0 to 1. */
    public float alpha() {
        return rest / step;
    }
}
