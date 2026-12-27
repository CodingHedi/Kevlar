# Testing a game

## Test the rules without a window

Most tests are plain JUnit tests of the `world` package. They need no libGDX backend.

```java
@Test
void jump_reachesTheSameHeightAtAnyFrameRate() {
    assertEquals(heightOfJump(30), heightOfJump(144), 0.01f);
}
```

Test what a player would report as a bug: damage, prices, collisions at the edge, what happens when the inventory is full, and what a level needs to be completed.

- **Simulation:** create a world with a seed, send commands for 600 steps, and check the result. Such a test finds errors that appear only after some time.
- **Repetition:** the same seed and the same commands give the same state.
- **Limits:** after 10,000 random commands, no position is `NaN`, no body has left the map, and the number of entities has a limit.
- **Saved games:** save, load, and compare. Also load an example file of each old version.

Compare `float` values with a tolerance.

## Use the headless backend for files and settings

`HeadlessApplication` starts libGDX without a window. `Gdx.files`, `Gdx.app` and `Preferences` work. `Gdx.gl` is null, so nothing can be drawn.

```groovy
// core/build.gradle
dependencies {
  testImplementation platform("org.junit:junit-bom:$junitVersion")
  testImplementation "org.junit.jupiter:junit-jupiter"
  testRuntimeOnly "org.junit.platform:junit-platform-launcher"
  testImplementation "com.badlogicgames.gdx:gdx-backend-headless:$gdxVersion"
  testRuntimeOnly "com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-desktop"
}

test {
  useJUnitPlatform()
  workingDir = rootProject.file('assets')
}
```

Start one application in `@BeforeAll`, and call `exit()` in `@AfterAll`. Box2D also needs its natives: `gdx-box2d-platform` with `natives-desktop`.

### Check the assets

A headless test can go through all names in the assets class, and check that each file exists with exactly this upper and lower case. It can also parse each level, each atlas file and each data file. A missing file is then found before somebody reaches that level.

On Windows, `exists()` ignores upper and lower case. Compare with the names in the list of the folder.

## Do not test drawing with mocks

A mock of `Gdx.gl` shows only that the code calls OpenGL. Keep the drawing code simple, and look at it.

## Let a person check the rest

An agent cannot judge whether a game feels right. For each change that a player sees, give the user a short list: how to start the game, what to do, and what should happen. Say that you did not see it yourself.

Do not open the game window on the user's desktop, unless the user agrees.
