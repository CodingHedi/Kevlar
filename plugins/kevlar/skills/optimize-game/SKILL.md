---
name: optimize-game
description: Use this skill when a libGDX game has a low frame rate, stutter, lag, high memory use, slow loading or a large download, or when the user asks to optimize it. Measures first, finds out whether the processor, the graphics card, garbage collection or loading is the cause, changes one thing, and measures again.
argument-hint: "[what is slow]"
license: Apache-2.0
---

# Make a game faster

Never optimize without a number before and after. A guess often makes the code worse, and not the game faster.

## 1. Describe the problem

Ask only for what is missing: on which device, in which situation, and since when. Then name the target: 60 frames per second are 16.6 ms for each frame, and 120 are 8.3 ms. Judge the slowest frames, not the average, because the player sees them.

A desktop computer hides the problems of a phone. If the problem is on a phone, the numbers must come from it.

## 2. Measure

Add a small measuring class, which a setting turns on. Do not leave it running in the released game.

```java
GLProfiler profiler = new GLProfiler(Gdx.graphics);
profiler.enable();
// At the end of each frame:
int drawCalls = profiler.getDrawCalls();
int textureChanges = profiler.getTextureBindings();
profiler.reset();
```

Record for the same situation of about 10 seconds:

| Number | How |
| --- | --- |
| time of `step` and of `draw` | `TimeUtils.nanoTime()` before and after |
| the slowest frame, and the 99th percentile | an array of the last 600 frame times |
| draw calls, texture changes | `GLProfiler` |
| memory in use | `Gdx.app.getJavaHeap()` |

Turn off vertical synchronization on desktop while you measure (`useVsync(false)`, `setForegroundFPS(0)`). Otherwise, each frame seems to need 16.6 ms.

The rules can be measured without a window: create a large world with a seed, run 10,000 steps in a headless test, and use Java Flight Recorder: `-XX:StartFlightRecording=filename=game.jfr`, then `jfr summary game.jfr` and `jfr print --events jdk.ObjectAllocationSample game.jfr`. This finds slow loops and allocations.

You cannot measure the drawing without a window. Give the user the command and the situation to play, and ask for the numbers.

## 3. Find the cause

| What you see | Probable cause | Look at |
| --- | --- | --- |
| the memory rises and falls like a saw, and frames stutter when it falls | objects are created in each frame | "No garbage in the loop" in `${CLAUDE_PLUGIN_ROOT}/standards/gdx/rendering_and_memory.md` |
| the memory only rises | something is never disposed, or a list grows | screens, levels, listeners, pools |
| many draw calls | too many textures, or changes of the state | the atlas, the order of drawing |
| `draw` is short, but the frame is long, and a smaller window helps | the graphics card fills too many pixels | large transparent images on top of each other, full-screen shaders, blending for opaque backgrounds |
| `step` is long and grows with the number of objects | a loop compares each object with each other | a grid or a hash of positions, fewer updates for objects that are far away |
| one long frame at a certain moment | a file is loaded, or a shader is compiled | load before the level starts |
| slow start on the web | the size of the download | sound quality, unused images, size of the atlas |

## 4. Change one thing

1. State the cause and the number that you expect after the change.
2. Make one change.
3. Measure the same situation again.
4. If the number is not clearly better, undo the change. A change without an effect only makes the code harder to read.

Start with the largest number. Changes that need little code usually help the most: an atlas, a missing `dispose`, a text that is created only when it changes.

Ask the user before you reduce what the player sees, such as the number of particles or the resolution, and before you restructure the code.

## 5. Report

A table with the numbers before and after, for the same device and situation. Then the cause, what you changed, what you tried without success, and what the user should measure on a real phone. If you could not measure something, say so, and do not claim that it is faster.
