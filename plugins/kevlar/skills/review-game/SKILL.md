---
name: review-game
description: Use this skill for every request to review, check or look over the code of a libGDX game (code that imports com.badlogic.gdx), and for stutter, a crash after a while, or a difference between platforms. It has the checklist of mistakes that only games have - resources that are never disposed, objects created in each frame, movement that depends on the frame rate, wrong viewports and resizing, progress that Android loses, code that a target platform does not support. With the `fix` argument, also corrects them. For general bugs, also use the review skill.
argument-hint: "[fix] [target]"
license: Apache-2.0
---

# Review the code of a game

This skill looks for mistakes that compile, pass the tests, and appear only while somebody plays. General bugs are the task of `/kevlar:review`. If the user asked for a complete review, run both.

- `fix`: also correct the findings. Without it, change nothing.
- `target`: nothing for the current branch with its uncommitted and new files, a pull request, a branch, a range, or a path.

## 1. Read the project

- `settings.gradle` for the platforms, `gradle.properties` for the version of libGDX, and the Java level of `core`.
- The pages in `${CLAUDE_PLUGIN_ROOT}/standards/gdx/`: `README.md`, `architecture.md`, `rendering_and_memory.md` and `platforms.md`.
- The main class, and how screens, batches and assets are created and disposed.

Collect the changed files with `git diff` against the default branch, and also the new files of `git status`. For a path, take all of its code. Then find out for each method: does it run once, for each event, or in each frame? Follow the calls from `render()`, `act()`, `draw()` and the step of the simulation. The same line can be fine in one and a mistake in the other.

## 2. Look for mistakes

**Resources**

- Each `Disposable` that is created: who disposes it, on each path? Look at screens that are replaced, at levels that are restarted, and at `resize`.
- Something is disposed twice, or while another object still uses it. An asset of the `AssetManager` is disposed directly.
- A texture, font or sound is loaded in a constructor that runs often.
- A static field holds a texture, a batch or the manager.

**Each frame**

- `new`, `cpy()`, text that is joined, streams, a lambda with a captured variable, boxed numbers.
- An object from a pool that is never freed, is freed twice, or keeps an old value because `reset()` forgets a field.
- Two nested loops with the same iterator of a libGDX collection.
- Files, `Preferences.flush()`, a log line or `findRegion` in each frame.

**Time**

- Movement, a timer or an animation that does not use the delta time or a fixed step. A factor that is applied in each frame.
- A delta time without a limit: what happens after a pause of 10 seconds? Can an object pass through a wall?
- Rules that use the real clock, and continue while the game is paused.

**Drawing**

- `begin` and `end` that do not match on each path, or a `ShapeRenderer` inside a batch.
- A viewport that `resize` does not update, `apply()` that is missing with several viewports, a projection that is not set after the camera moved.
- A screen position that is used as a world position without `unproject`.
- A texture for each image instead of an atlas. Changes of the texture or the blending for each object.
- A color of the batch that is not set back.

**Life cycle**

- Progress that is saved only in `dispose()`. Android often does not call it. `pause()` must save.
- A `FrameBuffer` or a generated texture that is not created again after `resume()`.
- An input processor, a sound or a listener of a screen that continues after `hide()`.
- A collection or a Box2D body that changes during the loop or in a contact callback.

**Platforms**

- Shared code with threads, `java.io.File`, `java.nio.file`, reflection, or a Java feature above the level of `core`.
- A file name whose upper and lower case differs from the file. It works on Windows only.
- Sound that starts before the first input on the web.
- A fixed resolution, and buttons that are too small for a finger or below the cutout.

**Structure**

- Rules that depend on drawing, so that no test can run them.
- Numbers for the balance of the game that are spread over the code.
- Random numbers without a seed in the rules.

## 3. Verify each finding

1. Follow the calls to prove that the code runs when you think it does. An allocation in `create()` is fine.
2. Say what the player notices: "after about 20 restarts of the level, the memory of the graphics card is full, and the game stops". Drop a finding without a consequence.
3. If a headless test can show it, write one: the same jump at 30 and at 144 frames per second, or 100 restarts.

Do not report a small allocation that happens once in a menu, or a style that you would choose differently.

## 4. Report

One entry for each finding, the most severe first:

```
high  screen/GameScreen.java:58  desktop, Android, web
  restart() creates a new TiledMap and never disposes the old one.
  The player notices: each restart needs more memory, until the game stops.
  Fix: dispose the old map before the new one is loaded, or load it through the AssetManager.
```

- **high:** a crash, lost progress, a feature that does not work on a target platform, or rules that depend on the frame rate;
- **medium:** visible stutter, wrong drawing after a resize, memory that grows slowly;
- **low:** a problem that only appears in a rare case.

Then list what you could not check by reading, with short instructions for the user: what to start, what to do, and what to look at.

## Fix mode

With `fix`, correct each finding that needs no decision, with the smallest change. Write a test first if the rules are affected. Run `./gradlew check`, and build the web version if the shared code changed. Ask before you change how the game feels, such as speed, gravity or the size of the view. Do not commit, unless the user asked for it.
