package com.example.runner;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

final class LevelScreen extends ScreenAdapter {
    private static final float LONGEST_FRAME = 0.1f;
    private static final float SPIKE_DISTANCE = 9f;

    private final RunnerGame game;
    private final SpriteBatch batch;
    private final int number;
    private final Viewport viewport = new ExtendViewport(16f, 9f);
    private final Texture hero = new Texture("hero.png");
    private final Texture spike = new Texture("spike.png");
    private final BitmapFont font = new BitmapFont();
    private final Array<Rectangle> spikes = new Array<>();
    private final Player player = new Player();
    private final Rectangle body = new Rectangle();
    private int score;
    private String scoreText = "Score: 0";

    LevelScreen(RunnerGame game, SpriteBatch batch, int number) {
        this.game = game;
        this.batch = batch;
        this.number = number;
        font.setUseIntegerPositions(false);
        font.getData().setScale(0.04f);
        for (int i = 1; i <= 20; i++) {
            spikes.add(new Rectangle(i * SPIKE_DISTANCE, 0f, 0.8f, 0.8f));
        }
    }

    @Override
    public void render(float delta) {
        if (Gdx.input.justTouched() || Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
            player.jump();
        }
        player.update(Math.min(delta, LONGEST_FRAME));
        moveSpikesAhead();
        updateScore();

        body.set(player.x, player.y, 0.9f, 1.4f);
        for (int i = 0; i < spikes.size; i++) {
            if (spikes.get(i).overlaps(body)) {
                game.startLevel(number);
                return;
            }
        }
        draw();
    }

    private void updateScore() {
        int reached = (int) player.x;
        if (reached > score) {
            score = reached;
            scoreText = "Score: " + score;
        }
    }

    /** Makes the level endless: a spike that left the view comes back in front of the player. */
    private void moveSpikesAhead() {
        for (int i = 0; i < spikes.size; i++) {
            Rectangle one = spikes.get(i);
            if (one.x < player.x - 20f) {
                one.x += spikes.size * SPIKE_DISTANCE;
            }
        }
    }

    private void draw() {
        ScreenUtils.clear(0.5f, 0.7f, 0.9f, 1f);
        viewport.getCamera().position.set(player.x + 5f, 4.5f, 0f);
        viewport.apply();
        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        for (int i = 0; i < spikes.size; i++) {
            Rectangle one = spikes.get(i);
            batch.draw(spike, one.x, one.y, one.width, one.height);
        }
        batch.draw(hero, player.x, player.y, 0.9f, 1.4f);
        font.draw(batch, scoreText, player.x - 2f, 8.5f);
        batch.end();
    }

    @Override
    public void resize(int width, int height) {
        if (width > 0 && height > 0) {
            viewport.update(width, height);
        }
    }

    /** Android can stop the game at any time after this. */
    @Override
    public void pause() {
        saveBest();
    }

    /** Runs when another screen starts, and when the game ends. */
    @Override
    public void hide() {
        saveBest();
    }

    private void saveBest() {
        Preferences saved = Gdx.app.getPreferences("runner");
        saved.putInteger("best", Math.max(score, saved.getInteger("best", 0)));
        saved.flush();
    }

    @Override
    public void dispose() {
        hero.dispose();
        spike.dispose();
        font.dispose();
    }
}
