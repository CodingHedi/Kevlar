# libGDX standard

These pages are for games written in Java with libGDX 1.14, for desktop, Android and the web. The [Java standard](../java/README.md) also applies, with the exceptions below.

| Page | Covers |
| --- | --- |
| [architecture.md](architecture.md) | game rules without drawing, the game loop, screens, input, saved games |
| [rendering_and_memory.md](rendering_and_memory.md) | who disposes what, no garbage in the loop, batches, cameras |
| [platforms.md](platforms.md) | Java version and limits of each platform, Android life cycle, web |
| [testing.md](testing.md) | tests without a window, tests of the simulation, what a person must check |

## What is different from other Java code

A game computes a frame in 16.6 ms at 60 frames per second. Garbage collection that stops the program is visible, above all on Android and in a browser. Two rules of the Java standard change for code that runs in each frame:

- **Objects can be mutable and reused.** An entity, a `Vector2` or a particle changes in place. Everywhere else, such as settings, levels, commands and saved games, use records.
- **Plain loops replace streams and `Optional`.** Use an index, and the collections of libGDX, such as `Array` and `IntMap`.

Do not apply these exceptions to code that runs once, such as loading or a menu. There, clear code comes first.

## Versions

- Read `gdxVersion` in `gradle.properties`. Look up a class in that version before you use it.
- `Pools` is deprecated since 1.14.0. Use `PoolManager`, or a `Pool` that the system owns.
- Before you add a library, check that it supports the web backend of the game. Many do not. Ask the user, as for each dependency.
