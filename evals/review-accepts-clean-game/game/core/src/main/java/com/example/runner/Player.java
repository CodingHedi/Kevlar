package com.example.runner;

final class Player {
    static final float SPEED = 4f;
    static final float GRAVITY = -25f;
    static final float JUMP = 11f;

    float x = 2f;
    float y;
    private float velocityY;

    void jump() {
        if (y == 0f) {
            velocityY = JUMP;
        }
    }

    void update(float delta) {
        x += SPEED * delta;
        // Exact for a constant acceleration, so a jump is equally high at any frame rate.
        y = Math.max(0f, y + velocityY * delta + GRAVITY * delta * delta / 2f);
        velocityY += GRAVITY * delta;
        if (y == 0f) {
            velocityY = 0f;
        }
    }
}
