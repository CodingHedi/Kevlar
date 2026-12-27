# Architecture of a game

## Separate the rules from the drawing

The rules of the game are in packages that do not use `com.badlogic.gdx.graphics`, `scenes`, `audio` or `Gdx.*`. They can use the math and the collections of libGDX. The drawing reads the state of the rules, and never changes it.

```
core
  world      the rules: entities, movement, combat, inventory. No drawing.
  screen     which part of the program is active: menu, game, pause
  render     draws a world. Has the batches, cameras and animations.
  input      turns keys, mouse, touch and gamepad into commands
  save       converts a world to a saved game and back
  assets     names and loads the files
lwjgl3, android, teavm     only the start of the program, and what a platform needs
```

A test then runs a thousand steps of the game without a window. The rules can also run on a server later.

An ArchUnit rule can check this: no class in `..world..` depends on `com.badlogic.gdx.graphics..` or on `com.badlogic.gdx.Gdx`.

## The game loop

### Run the simulation in steps of a fixed length

`render()` is called a different number of times on each machine. If the rules use the time of the frame directly, a jump has another height at 30 than at 144 frames per second.

```java
@Override
public void render() {
    int steps = clock.advance(Gdx.graphics.getDeltaTime());
    for (int i = 0; i < steps; i++) {
        world.step(STEP);
    }
    renderer.draw(world, clock.alpha());
}
```

- `clock` collects the time, and returns how many steps of 1/60 second are due.
- It limits a long frame, for example to 0.25 seconds. Otherwise, a pause of 10 seconds needs 600 steps at once, which makes the next frame even longer.
- `alpha` says how far the drawing is between two steps. The renderer draws between the last position and the current one, so that movement is smooth on a fast screen.
- A small game without physics can use the delta time directly. Then multiply each movement, timer and animation with it, and limit it.

### Never count frames

A timer counts seconds or steps, not calls of `render()`. `velocity *= 0.9f` in each frame also depends on the frame rate. Do it in a fixed step, or use `Math.pow(0.9, delta * 60)`.

### Change the world in one place

Collect what must be created or removed during a step, and apply it at the end. A change of a list during its loop skips elements. In Box2D, a body must not be created or destroyed inside a `ContactListener`.

## Entities

Start with plain classes that are composed of parts: a `Player` has a `Body`, a `Health` and an `Inventory`. Do not build a deep class tree such as `Entity > Living > Enemy > FlyingEnemy`.

An entity component system, such as Ashley, is worth its cost if many kinds of entities share behavior in changing combinations. It is a design decision, so ask the user.

Put numbers that a designer changes, such as speed, damage and prices, in a data file or in one class. Do not spread them over the code.

## Input

The input package turns events into commands, such as `new Move(1, 0)`, and the world executes them. The keyboard, a touch pad, a gamepad, a test and a replay then use the same path.

- Keep the keys in one map, so that the player can change them.
- Use an `InputMultiplexer`: the user interface gets the event first, and the game gets what remains.
- Convert screen positions with `viewport.unproject(...)`.

## Screens

- `Game` holds what lives as long as the program: the batch, the `AssetManager`, the settings. It passes them to the constructor of each screen. Do not use static fields: Android can keep them after the game was closed and started again.
- `setScreen` calls `hide()` of the old screen, and never `dispose()`. Decide in one place who disposes it.
- Use Scene2D (`Stage`, `Table`, `Skin`) for menus and the user interface. Do not use it for the world.

## Randomness

The world gets a `RandomXS128` with a seed from outside. Do not use `MathUtils.random` in the rules. With the seed and the commands, a test or a bug report can repeat a game exactly.

## Saved games

- Save a record of its own, not the live objects. Then the code can change without breaking old files.
- Write a version number, and convert old versions while loading. Keep one example file of each version for a test.
- Write to a second file first, and rename it. A crash then never leaves half a file.
- Use `Gdx.files.local` on Android and desktop. On the web, use `Preferences`, because the browser has no files.
- A saved game comes from outside. Check its values, and show a message if it cannot be read.
