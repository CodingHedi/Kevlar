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
        x += SPEED / 60f;
        velocityY += GRAVITY * delta;
        y = Math.max(0f, y + velocityY * delta);
        if (y == 0f) {
            velocityY = 0f;
        }
    }
}
