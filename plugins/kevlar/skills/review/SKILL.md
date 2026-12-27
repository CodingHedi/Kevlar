---
name: review
description: Review Java code for bugs and security holes, for a pull request, a branch, uncommitted changes or a path. Checks logic, edge cases, exceptions, concurrency, transactions, queries, SQL migrations, access rights, secrets and new dependencies, and gives a specific failure scenario for each finding. With the `fix` argument, also fixes the bugs, each with a test. Use when the user asks to review a change or a pull request, to look for bugs or security problems, or to check that code works. For style and conventions, use review-standard.
argument-hint: "[fix] [target] [intent]"
license: Apache-2.0
---

# Review code for bugs and security holes

This skill checks that code does what it must do for each possible input, that it reports failures, and that nobody can misuse it. It does not judge style: `/kevlar:review-standard` does.

## Arguments

- `fix`: also fix the bugs, in several passes. Without it, change nothing.
- `target`: nothing for the current branch with its uncommitted and new files, a pull request number or URL, a branch, a range such as `main..feature`, or a path for all of its code.
- `intent`: any other text says what the code must do.

## 1. Find out what the code must do

Write a short list of the expected behaviors, with the source of each one: the intent, the description of the pull request and its issues, the commit messages, the documents and decision records, the Javadoc, and the existing tests.

If two sources disagree, report it as a finding that needs a decision. If no source says what the code must do, write down what you assume.

## 2. Collect the code

```sh
java "${CLAUDE_PLUGIN_ROOT}/scripts/Scope.java" [target]
```

The script lists the files, the command that shows their changes, the Maven or Gradle modules, the modules that depend on them, and the SQL migrations. If it cannot run, collect the files with git or with your search tools.

Read each changed file completely, not only the diff. Then search for the callers of each changed method, and for the code that uses each changed type, column, JSON field and setting. A configuration file, a template, an SQL text or another program can also use a name.

When you review changes, report only problems that the change adds or makes worse. List older bugs separately.

## 3. Build and test

If the checks already passed on exactly this code, do not run them again. Otherwise, run the tests of the changed modules and of the modules that depend on them, with the project's wrapper:

- Maven: `./mvnw -q test -pl <module>,<module> -am`
- Gradle: `./gradlew :<module>:test`

Report a failing test as a finding. If it also fails without the change, it is an older problem. If the code can run, try it with real input. If you cannot run something, continue by reading, and say so in the report.

## 4. Look for bugs

Take each changed method. Follow each kind of input through the code to the result. Read `${CLAUDE_PLUGIN_ROOT}/standards/java/implementation.md` for the reasons behind most of these points.

- **Logic:** a wrong condition, operator or variable; an off-by-one error; an early `return` that skips work; a `switch` or `if` chain that ignores a case; a `default` that accepts constants added later.
- **Null and missing values:** a value from a map, a query, JSON, a header or an old row; `Optional.get`; a boxed value that is converted to a primitive.
- **Edge cases:** empty, one, many, duplicates; zero, negative, maximum, overflow in `int`; division and rounding; spaces, accents, case; the end of a month, a leap year, a change to summer time, another time zone.
- **Comparison:** `==` on boxed numbers or strings; `BigDecimal.equals`; `equals` and `hashCode` that use a field that changes; a comparator that subtracts.
- **Exceptions:** a failure that is hidden, turned into an empty result, logged twice, or stripped of its cause; a checked exception that leaves a transaction committed; an `InterruptedException` that is lost.
- **State after a failure:** a partial change, a file that is half written, a message sent for a transaction that rolls back.
- **Resources:** a stream, a connection, `Files.lines` or an executor that is not closed; a cache or a queue without a limit; a call without a timeout.
- **Concurrency:** a mutable field in a singleton; check then act; a lock held during slow work; a future whose failure nobody reads; two requests or two instances that change the same row.
- **Collections:** a change during the loop; `toMap` with duplicate keys; an unmodifiable list that somebody changes; an order that a `HashMap` decides; a quadratic loop on realistic sizes.
- **Compatibility:** each caller still works; saved data, messages and JSON of the previous version can still be read; an API client does not break.
- **Intent:** each behavior from step 1 is there, and nothing that the sources forbid.
- **Tests:** each behavior and each edge case that applies has a test that would fail without the code. A test without a useful assertion, or one that only checks a mock, counts as missing. Look for tests that were removed, disabled or weakened.

If the code uses Spring, also read `${CLAUDE_PLUGIN_ROOT}/standards/spring/README.md` and the page for each kind of file: `web.md`, `persistence.md`, `security.md`. Look in particular for:

- a proxied annotation without effect: a call inside the same object, a private or final method;
- a transaction on the wrong level, around a remote call, or that does not roll back;
- a query in a loop, a lazy relation outside the transaction, a page with a fetch join;
- `@Valid` that is missing on the body or on nested objects;
- a setting that does not exist in this version of Spring Boot.

### SQL migrations

For each migration that `Scope.java` lists, go through "Migrations" in `${CLAUDE_PLUGIN_ROOT}/standards/spring/persistence.md`. A released migration that changed is always a finding. Imagine the table with the rows of production: which statement fails, loses data or locks the table for long? Can the previous version of the program still run?

## 5. Check security

Read the change again as an attacker. Everything from outside the process is untrusted: requests, headers, files, messages, and the answers of other systems. Data that a user wrote remains untrusted when it comes back from the database.

- **Access:** each new or changed endpoint, listener and job: who may call it, and where is that checked? For each ID from outside: where does the code check that this user may use this object? Follow the path from the controller to the query. If the check is missing, it is a finding of high severity.
- **Fields:** can a caller set a field that is not theirs, such as a role, an owner or a price?
- **Injection:** SQL, JPQL, a command, a path, a template, a regular expression, a header or a log line built from input.
- **Output:** an entity, a field, an error text or a count that shows too much. HTML from a user without sanitizing.
- **Requests from the server:** a URL or a host from input. A redirect from input.
- **Limits:** the size of a page, a file, a list or a text; the number of attempts.
- **Secrets:** in code, settings, tests, logs, `toString`, and in files that git should ignore.
- **Settings:** a protection that is turned off, a wide `permitAll`, an exposed Actuator endpoint, `*` in CORS.
- **Dependencies:** for each new or changed one, follow `${CLAUDE_PLUGIN_ROOT}/standards/java/dependencies.md`. Report one that the user did not agree to.

## 6. Verify each finding

1. Try to disprove it. Look for a check somewhere else, a caller that never sends that input, a constraint in the database, a type that makes it impossible. If you find one, drop the finding.
2. If it is easy, reproduce it with a small test or a request. Mark it **confirmed**. Mark a finding from reading alone **likely**.
3. Drop a concern that you cannot write as "this input or state leads to this wrong result".

Do not leave a trial in the code. Do not fill the report: no findings is a valid result.

## 7. Report

One entry for each finding, the most severe first:

```
high  order/OrderController.java:41  likely  security
  A logged-in user can read each order: GET /orders/{id} loads it by ID and never
  compares the customer.
  Expected: 404 for the order of another customer.
  Fix: findByIdAndCustomerId, with the customer from the security context.
```

- **high:** a wrong result, lost data, a crash or a security hole in normal use, or that somebody can cause from outside;
- **medium:** a wrong result in a case that a user can reach;
- **low:** an unlikely case, or a missing test for code that works.

Then add the findings that need a decision, the older bugs, and what you checked: the expected behaviors with their sources, the commands with their results, and what you could not check.

## Fix mode

With `fix`, repeat:

1. Review the current state (steps 3 to 6). Stop if there is nothing to fix.
2. For each finding that needs no decision: write a test that fails because of the bug, see it fail, fix the cause with the smallest change, and see it pass.
3. Look for the same mistake in the rest of the target.
4. Run the tests of the modules, and start the next pass.

Stop after three passes, or if a finding comes back. Do not commit, unless the user asked for it.

Ask instead of fixing if the sources disagree, or if the fix changes a public API, the stored data, the access rights or a dependency. Give your recommendation.
