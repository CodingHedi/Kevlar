---
name: new-game
description: Use this skill when the user wants to start a new game or prototype with libGDX, or to set up a libGDX project. Creates a Java project for desktop, Android and the web that builds and has tests from the start. Asks for the platforms, the web backend and the kind of game, generates the project with gdx-liftoff, sets the Java version, and adds the package structure, a fixed simulation step, headless tests and CI.
argument-hint: "[name] [kind of game]"
license: Apache-2.0
---

# Create a libGDX game

This skill creates a project that starts on each chosen platform, with tests of the game rules. It creates no game content that the user did not ask for.

## 1. Ask what is needed

Ask in one message, with your recommendation:

1. The name of the game, its package, such as `com.example.mygame`, and the folder.
2. The platforms: desktop, Android, web. Recommendation: desktop from the start, because it is the fastest to try. The others can be added at the start without much cost.
3. If web is chosen: TeaVM (Java 17 in the shared code, a smaller third-party project) or GWT (Java 11, no records, maintained by libGDX). Recommendation: TeaVM. Read "TeaVM or GWT" in `${CLAUDE_PLUGIN_ROOT}/standards/gdx/platforms.md`.
4. The kind of game: 2D from above, platformer, puzzle, card game, 3D. Pixel art or not, and the size of the visible world. Physics with Box2D only if objects must push, fall and turn. For a platformer or a tile game, simple collisions with rectangles feel better and are easier to test.

Do not ask about what the user already said.

## 2. Check the tools

- `java -version`: gdx-liftoff and the build need JDK 17 or later.
- Android needs the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`). If it is missing, tell the user. Create the module anyway if the user wants it, but leave it out of `settings.gradle` until the SDK is there, and say that you did not build it.

## 3. Generate the project

Take the newest release of [gdx-liftoff](https://github.com/libgdx/gdx-liftoff/releases) from GitHub. Compare the SHA-256 of the file with the one that GitHub shows. Run it in an empty temporary folder:

```sh
java -jar gdx-liftoff-<version>.jar --sample DEFAULT
```

This needs no window. It writes the project to `build/dist/sample`, with the modules `core`, `lwjgl3`, `android`, `ios` and `teavm`. For GWT, use `--sample GWT`, which writes `core`, `lwjgl3` and `html`, with example libraries that you must remove from `core/build.gradle` and from the `.gwt.xml` files.

If the user prefers to choose the extensions in the window of gdx-liftoff, let them do this step, and continue with step 4.

Copy the project to its folder, without `build/`. Then:

1. Remove the modules that are not needed, from `settings.gradle`, from `configure(subprojects - project(':android'))` and the `buildscript` block in `build.gradle`, and from the disk. `ios` is never needed for these platforms.
2. Rename the package, `appName`, `applicationId`, `namespace`, the main classes, and the title of the window. Search for `liftoff` until nothing is left. Set `projectVersion=0.1.0`.
3. Set the Java level: 17 in `build.gradle`, in `lwjgl3/build.gradle` (three places) and in `compileOptions` of Android. With GWT, set 11 for `core`.
4. In `core/build.gradle`, set `options.release`, so that the compiler refuses an API that is too new.
5. Remove the repositories that nothing needs: `mavenLocal()`, the snapshots and `jitpack.io`. Each one can deliver code to the build. Keep `https://teavm.org/maven/repository/` only if the web build fails without it.
6. `gradle/gradle-daemon-jvm.properties` makes Gradle download a JDK 21. Tell the user, and delete the file if they do not want that.
7. Set `distributionSha256Sum` in `gradle-wrapper.properties`.

## 4. Add the structure

Read `${CLAUDE_PLUGIN_ROOT}/standards/gdx/architecture.md`, and create only the packages that the first version needs:

- `world`: a class for the state of the game with `step(float seconds)`, and [FixedStep.java](templates/FixedStep.java);
- `screen`: one `Screen`, which calls the world and the renderer;
- `render`: one class that draws the world, with a viewport in world units;
- the main class extends `Game`, owns the batch and the `AssetManager`, and disposes both.

The first version shows one thing that the player can move. It proves the path from the input through the rules to the drawing.

## 5. Add tests and checks

1. Add the test dependencies from `${CLAUDE_PLUGIN_ROOT}/standards/gdx/testing.md`, with `junitVersion` in `gradle.properties`.
2. Copy [FixedStepTest.java](templates/FixedStepTest.java), and write a test of the world: a command moves the player by the right distance, at 30 and at 144 frames per second.
3. Copy [ArchitectureTest.java](templates/ArchitectureTest.java). It keeps drawing out of the rules.
4. Run `/kevlar:setup-project` for the formatter, Error Prone, NullAway, CI and the files of the project. Add its `java-checks` plugin to `core` and to the module of the desktop, not to the Android module, which has another Java plugin.

## 6. Check it

Run each of these, and show the results:

```sh
./gradlew check
./gradlew :lwjgl3:jar
./gradlew :teavm:gdx_teavm_web_js_release_build
./gradlew :android:assembleDebug
```

Leave out the modules that the game does not have. For the web, a build that passes does not prove that the page works. If a headless browser is available, open the page on `127.0.0.1`, read its console, and look at a screenshot.

Do not open the desktop version yourself, unless the user agrees. Give the user the command: `./gradlew :lwjgl3:run`.

Then `git init` if there is no repository, and one commit. Ask before you create a repository on a server.

## 7. Report

- The folder, the modules, the Java level of each one, and the versions.
- The command that starts the game on each platform.
- What you built and what you could not check, such as Android without an SDK.
- A list of two or three small next steps. Each one is a task for `/kevlar:implement`.

Write a short `CLAUDE.md` for the project: what the game is, the commands, the platforms with their Java level, and where the rules, the drawing and the assets are.
