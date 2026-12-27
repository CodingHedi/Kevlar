# Testing

## What to test

### Write the test first, and see it fail

Write a test that describes the wanted behavior. Run it, and check that it fails because the behavior is missing, not because of a typo. Then write the code. A test that never failed can pass for the wrong reason.

For a bug, the first test reproduces it.

### Test behavior, not the structure of the code

A test calls what other code calls: a public method, an endpoint, a message. It checks the result or the visible effect. It still passes after a refactoring.

Do not test a private method, a getter, or that one method calls another. Do not make a method visible only for a test.

### Cover the limits and the failures

Next to the normal case, test the cases that the change makes possible: an empty collection, null where it is allowed, the first and last valid value, the first invalid value, a duplicate, a missing record, a user without the right, a failure of the other system.

Do not write a test only to raise the coverage. Coverage shows which code no test runs. It does not show that the tests check something.

### Choose the smallest test that can find the bug

| The code | The test |
| --- | --- |
| Calculations and rules | A plain JUnit test, without a framework |
| SQL, mappings, migrations | A test with the same database product as production |
| JSON, status codes, access rights | A test of the web layer ([../spring/web.md](../spring/web.md#test-the-web-layer)) |
| The wiring of the application | One or a few tests that start all of it |
| Rules between packages | An ArchUnit test ([build.md](build.md#archunit-checks-the-dependencies-between-packages)) |

## Writing a test

### Give the test a name that says what must be true

Follow the pattern of the project. Without one, write the behavior: `cancel_refusesAShippedOrder`, or a sentence in `@DisplayName`. The name alone must explain a failure in the CI log.

### Show the input, the call and the expected result

- Separate the preparation, the call and the checks with an empty line.
- Show the values that matter in the test. Hide the others in a helper method, such as `anOrder().withStatus(SHIPPED)`.
- Write the expected value as a literal. Do not calculate it with the same formula as the code.
- Test one behavior. Several assertions about one result are fine.
- Use the assertion library of the project, usually AssertJ. `assertThat(list).containsExactly(a, b)` shows more in a failure than `assertTrue(list.equals(...))`.
- For an exception, check its type and the part of the message that matters: `assertThatThrownBy(() -> order.cancel()).isInstanceOf(OrderShippedException.class)`.

### Use a parameterized test for one rule with several values

Use `@ParameterizedTest` if only the values change. If the body needs an `if`, write separate tests.

## Deterministic tests

A test gives the same result on each run: on a fast machine or a loaded one, alone or with other tests, in each time zone and language.

- **Time:** inject a fixed `Clock`. Do not read the real time.
- **Waiting:** never `Thread.sleep` and then assert. Wait for the event with a time limit, for example with a `CountDownLatch` or Awaitility.
- **Blocking:** give each blocking call a time limit, so that a bug fails the test instead of stopping the build.
- **Order:** do not depend on the order of a `HashMap`, of files in a folder, or of rows without `ORDER BY`.
- **Randomness:** use a fixed seed, and print it on a failure.
- **Shared state:** each test creates its own data. It does not depend on another test, and does not leave a changed static field, system property or file. Use `@TempDir` for files, and port 0 for a server.
- **Network:** no test connects to a real external system.

If a test fails sometimes, find the cause. Do not run it again until it passes, and do not disable it without an issue that names the reason.

## Mocks and databases

### Mock only the limits of the system

Use the real objects of the domain. Replace what is slow or outside the program: an HTTP client, a mail server, the clock. Prefer a small fake that you write over a mock with many `when(...)` lines.

Do not mock a type that you do not own, such as `HttpClient` or `EntityManager`. Wrap it in a class of the project, mock that class, and test the class itself against a local server (WireMock or MockWebServer) or a real database.

Use `verify` only if the call is the result, such as an email that must be sent.

### Test a query on the real database product

H2 accepts SQL that PostgreSQL, MySQL or Oracle refuse, and handles locks and types differently. Use Testcontainers, or the embedded product itself for SQLite or H2. Create the schema with the project's migrations, so that the tests check them too.

If Docker is not available on the machine, say that these tests did not run.
