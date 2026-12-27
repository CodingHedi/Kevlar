package com.example.runner;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class RunnerGame extends Game {
    private SpriteBatch batch;

    @Override
    public void create() {
        batch = new SpriteBatch();
        startLevel(1);
    }

    /** Starts a level, also after the player lost. */
    void startLevel(int number) {
        setScreen(new LevelScreen(this, batch, number));
    }

    @Override
    public void dispose() {
        if (getScreen() != null) {
            getScreen().dispose();
        }
        batch.dispose();
    }
}
