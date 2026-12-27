# Platforms

## Java version of each module

The shared code runs on each platform, so the weakest one decides.

| Module | Java level | Why |
| --- | --- | --- |
| `core` with TeaVM | 17 | records, sealed types and switch expressions work on all three platforms |
| `core` with GWT | 11 | libGDX uses GWT 2.11: no records, no text blocks, no switch expressions |
| `lwjgl3` | 17 or later | runs on a JDK that you can ship with the game |
| `android` | 17 | the build converts the language features for old phones |
| `teavm` | 17 | the plugin needs it |

- Set the level of `core` with `options.release`, so that the compiler refuses a newer API.
- An API of Java 17 can still be missing on Android or on the web. On Android, core library desugaring adds a part of it, and the check `NewApi` of Android Lint finds the rest. On the web, only a build shows it, so build the web version in CI.

## TeaVM or GWT

Both turn the game into a web page. TeaVM is the default of this standard.

| | TeaVM | GWT |
| --- | --- | --- |
| Input | compiled classes | the source code of the game and of each library |
| Language level | 17 | 11 |
| Who maintains it | a third-party project, `gdx-teavm` | the libGDX project |
| Libraries | most, without special support | only those with a `.gwt.xml` file |

If a library needs reflection on the web, name its classes: `preservedClasses` for TeaVM, or `gdx.reflect.include` for GWT.

## Rules for the shared code

- No `java.io.File`, `java.nio.file`, `java.awt` or sockets. Use `Gdx.files` and `Gdx.net`.
- No threads, no blocking calls, no `Thread.sleep`.
- No reflection of your own. Use a factory with a `switch` or a map of constructors.
- With GWT, also no `String.format`, `System.nanoTime` or `Class.forName`. Use `TimeUtils.nanoTime()`.
- If a platform needs its own code, define an interface in `core`, and pass an implementation from the launcher. Do not write `if (Gdx.app.getType() == ...)` in the rules.

## Files

| Handle | Desktop | Android | Web |
| --- | --- | --- | --- |
| `Gdx.files.internal` | read only | read only, inside the APK | read only, loaded before the start |
| `Gdx.files.local` | next to the program | private folder | do not use for saved games, use `Preferences` |
| `Gdx.files.external` | home folder of the user | needs care with permissions | not available |

The name of a file is case-sensitive on Android, on Linux and on the web, but not on Windows. Write all asset names in lower case, with `_`. A test can check that ([testing.md](testing.md#check-the-assets)).

`internal("folder").list()` does not work everywhere. Use the generated `assets.txt`, or name each file.

## Sound

- `Sound` is for short effects, and stays in memory. On Android, it must be shorter than about 1 MB uncompressed. `Music` reads from the file.
- OGG and MP3 work on the three platforms. OGG does not work on iOS.
- A browser plays sound only after the first click or key. Start the music from an input event.

## Android

- **The system can stop the game at any time after `pause()`.** Save there. `dispose()` is often not called.
- After `resume()`, libGDX loads the managed textures again. The content of a `FrameBuffer`, and a texture made from a `Pixmap` that was disposed, are lost. Create them again.
- Handle the back key: `Gdx.input.setCatchKey(Input.Keys.BACK, true)`.
- Turn off sensors that the game does not use, such as the accelerometer, because they need battery.
- A phone has a slow graphics card and a high resolution. Test on a real one.
- The keys that sign a release are not in the repository.

## Web

- Everything is downloaded before the start, so the size counts. Compress the sound, and remove unused images.
- The window can change its size, and the tab can lose the focus. Stop the game and the sound on `pause()`.
- WebGL has a lower limit for the size of a texture on phones. Keep each atlas page at 2048 pixels or less.
