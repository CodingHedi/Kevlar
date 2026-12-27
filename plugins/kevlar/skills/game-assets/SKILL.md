---
name: game-assets
description: Use this skill when the user adds or changes sprites, animations, tilesets, Tiled maps, fonts, music or sound effects in a libGDX game, sets up a texture atlas, uses Aseprite files, or has missing, blurred or wrong assets. Exports Aseprite files from the command line, packs them into an atlas with Gradle, names them in one class, and loads them with AssetManager.
argument-hint: "[what to add]"
license: Apache-2.0
---

# Add assets to a game

The sources of the images are in `art/`, and what the game loads is in `assets/`. A Gradle task creates the second from the first, so that nobody edits an exported image.

If the project has another way that works, follow it. Never change or overwrite the source file of an artist without asking.

## 1. Set up the pipeline

Do this once, if the project has no atlas yet:

1. Copy [sprites.gradle](sprites.gradle) to `gradle/sprites.gradle`, and add `apply from: 'gradle/sprites.gradle'` to the root `build.gradle`.
2. Copy [pack.json](pack.json) to `art/pack.json`. If the game has no pixel art, change both filters to `Linear`.
3. Ask the user where Aseprite is, if `aseprite --version` does not work. The path belongs in `~/.gradle/gradle.properties` as `asepritePath=...`, not in the project.
4. Run `./gradlew packSprites`, and look at the created `assets/atlas/sprites.png`.

Without Aseprite, put numbered images such as `hero_walk_0.png` into a folder, and let `packSprites` read that one.

## 2. Images and animations

- One Aseprite file for each character or object, with one tag for each animation: `idle`, `walk`, `attack`. All frames have the same size, and the feet are at the same place in each of them.
- Add a tag even for one image. Without a tag, `tree.aseprite` becomes the region `tree_`, with a `_` at the end.
- The name in the atlas is `<folder>/<file>_<tag>`: `enemies/bat_fly`. Write all names in lower case.
- Do not draw an image yourself and present it as final. A simple placeholder is fine if you say so.

```java
Animation<TextureRegion> walk =
        new Animation<>(0.1f, atlas.findRegions("hero_walk"), Animation.PlayMode.LOOP);
```

`findRegions` returns an empty list for a wrong name, and `findRegion` returns null. Check it while loading, not while drawing. The export does not contain the duration of each frame. If the frames have different ones, export them with `--data` and `--list-tags`, and ask before you build that.

An `AtlasRegion` can be trimmed. Draw it as an `AtlasSprite`, or add its `offsetX` and `offsetY`. If that is too much work, set `stripWhitespaceX` and `stripWhitespaceY` to `false`.

## 3. Maps

- Maps from Tiled are in `assets/maps/`, with their tileset. Load them with `TmxMapLoader` through the `AssetManager`.
- Do not compress the layers with `zstd`. libGDX reads `csv`, `gzip` and `zlib`.
- The map says where things are, and the code says what they do. Convert the objects of the map to types of the game while loading. Report an unknown type or a missing property with the name of the map.
- Give the tileset a margin and a spacing. Otherwise, lines appear between the tiles.

## 4. Fonts

Create the sizes that the game needs. FreeType (`gdx-freetype`) needs natives, and support on the web must be checked for the chosen backend. A `BitmapFont` file works on each platform. Check that the font has the letters of all languages of the game, such as accents, and that its license allows shipping it.

## 5. Sounds

Short effects are `Sound`, and music is `Music`. Use OGG or MP3 with a rate of 44.1 kHz. Read "Sound" in `${CLAUDE_PLUGIN_ROOT}/standards/gdx/platforms.md` for the limits on Android and on the web.

## 6. Name, load, test

1. Name each file once, in the assets class, as an `AssetDescriptor`.
2. Load it through the `AssetManager`, and dispose nothing that the manager loaded.
3. Extend the test that checks all assets: the file exists with exactly this name, and each region that the code uses is in the atlas.
4. For each file that somebody else made, note the author, the source and the license in `assets/CREDITS.md`. Do not add a file without a known license.

Commit the sources, the atlas and the code together. Then run every check, and tell the user what to look at in the game, because you did not see it move.
