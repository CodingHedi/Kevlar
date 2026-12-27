# Rendering and memory

## Resources

### Dispose what you create

Java does not free the memory of the graphics card. Whoever creates one of these must dispose it: `Texture`, `TextureAtlas`, `SpriteBatch`, `ShapeRenderer`, `BitmapFont`, `Skin`, `Stage`, `FrameBuffer`, `ShaderProgram`, `Pixmap`, `Sound`, `Music`, `ParticleEffect`, `TiledMap` and its renderer, a Box2D `World`, `Shape` and `Box2DDebugRenderer`.

- The class that creates a resource owns it, implements `Disposable`, and disposes it once.
- A class that receives a resource does not dispose it. A `Stage` disposes its batch only if it created it. `new Stage(viewport, batch)` leaves the batch to you.
- A `Skin` disposes its atlas and its fonts.
- A `Pixmap` can be disposed as soon as the texture exists.

### Load through one `AssetManager`

It counts the users of each file, loads in the background, and loads each file once. Do not call `new Texture(...)` in an entity or a screen.

- Name each file in one class, with an `AssetDescriptor`, so that a typo is in one place.
- Load the files of a level before it starts, and show progress with `update(17)`. `finishLoading()` stops the program, and does not work for all files on the web.
- What the manager loaded, only `manager.unload` or `manager.dispose` frees. Do not call `dispose()` on it.
- Do not keep the manager in a static field.

## No garbage in the loop

Code that runs in each frame creates no objects. Look for these in `render()`, `draw()`, `act()`, `step()` and everything that they call:

| Creates garbage | Instead |
| --- | --- |
| `new Vector2()`, `vector.cpy()`, `new Rectangle()`, `new Color()` | a field that is reused, or `x` and `y` as `float` |
| `"Score: " + score`, `String.format` | change the text only when the number changes, or a `StringBuilder` field |
| streams, a lambda that uses a local variable, boxed numbers | a loop with an index |
| `for (T t : list)` on a `java.util` list | an index, or the `Array` of libGDX |
| `HashMap<Integer, T>` | `IntMap<T>`, `ObjectMap` |
| short-lived objects, such as bullets | a pool |

The `Array` of libGDX reuses its iterator, so two nested `for` loops over the same `Array` fail. Use an index for the inner one.

Pools:

```java
private final Pool<Bullet> bullets = new DefaultPool<>(Bullet::new);
```

`Bullet` implements `Pool.Poolable`, and `reset()` clears all of its fields. Free an object once, and do not keep a reference to it. A pool is worth it only for objects that are created often.

Do not optimize without a measurement outside of these rules. `/kevlar-gdx:optimize-game` says how to measure.

## Drawing

### Let the batch collect

Each `flush` of a `SpriteBatch` is a call to the graphics card, and it is expensive. The batch flushes when the texture, the shader, the blending or the projection changes, and at `end()`.

- Pack the images into one or a few atlases ([game assets](../skills/game-assets/SKILL.md)).
- Use one batch for the whole program, with one `begin` and `end` for each camera.
- Draw in the order of the layers, and inside a layer in the order of the textures.
- A `ShapeRenderer` cannot run between `batch.begin()` and `batch.end()`.
- Draw only what the camera sees.

### Use world units and a viewport

- The world has its own unit, such as 1 for a tile or a meter. Do not calculate the rules in pixels. Box2D needs objects between 0.1 and 10 units.
- Choose the viewport on purpose: `FitViewport` keeps the ratio with bars, `ExtendViewport` shows more of the world, and `ScreenViewport` is for a user interface in pixels.
- `resize` calls `viewport.update(width, height)` for each viewport. Pass `true` to center the camera of a user interface. On desktop, a minimized window reports the size 0, so ignore it.
- Call `viewport.apply()` before you draw with it if there are several.
- Set `batch.setProjectionMatrix(camera.combined)` after each `camera.update()`.
- Leave space for the cutout of a phone, with `Gdx.graphics.getSafeInsetTop()` and the others.

### Keep pixel art sharp

- Use the filter `Nearest` for enlarging and reducing. Scale by whole numbers.
- Add a padding of 2 pixels and `duplicatePadding` in the atlas. Otherwise, the color of a neighbor appears at the edges.
- Round the position of the camera to whole pixels. Do not round the positions in the rules.

### Clear the screen once in each frame

Use `ScreenUtils.clear(...)`. Without it, the last frame remains visible.

## Threads

OpenGL works only in the thread that calls `render()`. A result from another thread, such as a network answer, comes back with `Gdx.app.postRunnable`. Do not touch the world or a texture from another thread. The web has no threads.
