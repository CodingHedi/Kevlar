# Implementation

These rules are about the body of methods. [api_design.md](api_design.md) is about their signatures.

## Error handling

### Never swallow an exception

A `catch` block does one of these things:

- it handles the failure, so that the result is correct without the operation;
- it throws another exception, with the original one as its cause;
- at the top of the program, such as a request handler, a message listener or a scheduled job, it logs the exception and answers.

An empty block, a block that only logs, and a block that returns `null` or an empty list hide the failure from the caller. If ignoring an exception is correct, say why in a comment.

```java
// Bad: the caller believes that the customer has no orders.
try {
    return client.ordersOf(customer);
} catch (IOException e) {
    log.warn("Could not load orders", e);
    return List.of();
}

// Good
try {
    return client.ordersOf(customer);
} catch (IOException e) {
    throw new OrdersUnavailableException(customer, e);
}
```

### Log or throw, not both

If each layer logs the exception and throws it again, one failure fills the log with copies. The place that handles the exception logs it once, with its stack trace.

### Catch the narrowest type

Catch the exceptions that the code expects. Catch `Exception` only at the top of the program. Do not catch `Throwable`, `Error` or `NullPointerException`: they show a bug or a broken JVM.

### Restore the interrupt

`InterruptedException` means that somebody asked the thread to stop. Let it pass if the method can declare it. Otherwise, call `Thread.currentThread().interrupt()` and stop the work. If a block catches `Exception`, check whether an `InterruptedException` can reach it.

### Close each resource with try-with-resources

Use it for streams, connections, `Files.lines`, `Files.list`, `Files.walk`, and for a `Stream` that holds a database cursor. A `finally` block that closes by hand often hides the first exception.

### Set a limit on each call to another system

Set a connection timeout and a read timeout on each HTTP client, database pool and queue. Many defaults wait forever, so one slow system can block every thread.

Retry only an operation that can safely run twice, for a failure that can pass. Limit the number of attempts, and wait longer after each one.

## Numbers, text and time

### Compare values with `equals`

`==` compares references for `String`, `Integer`, `Long`, `BigDecimal` and `Instant`. It seems to work for small cached numbers, then fails for others.

`new BigDecimal("1.0").equals(new BigDecimal("1.00"))` is false. Compare amounts with `compareTo`.

### Calculate money exactly

- Create a `BigDecimal` from a `String` or with `valueOf`, never with `new BigDecimal(0.1)`.
- Give each division a scale and a `RoundingMode`, because a division without them throws if the result has no end.
- Round once, at the place that the business rule names.

### Check for overflow

Use `Math.addExact`, `Math.multiplyExact` and `Math.toIntExact` where a value from outside can be large. If one factor is a `long`, make sure that the multiplication happens in `long`: `count * 1000L`.

### Name the charset, the locale and the zone

The result must not depend on the machine.

- Charset: `getBytes(StandardCharsets.UTF_8)`. Before Java 18, the default depends on the system.
- Locale: `toLowerCase(Locale.ROOT)` for technical text, and the user's locale for display.
- Zone: `LocalDate.now(clock)`, and an explicit `ZoneId` to convert between an `Instant` and a date.

### Use `java.time`

- `Instant` for the time of an event, `LocalDate` for a birthday or an invoice date, and `ZonedDateTime` for a future appointment, because the rules of a time zone can change.
- `Duration` for elapsed time. Measure it with `System.nanoTime()`, because the wall clock can be corrected while the program runs.
- Not `Date`, `Calendar` or `SimpleDateFormat`. If an old API needs them, convert next to the call.

### Inject a `Clock`

Code that needs the current time gets a `java.time.Clock` from its constructor. A test then sets the time. Do the same with a random generator or an ID generator, if the result depends on it.

## Writing code

### Return early

Check the special cases first, and return or throw. The main case then has no indentation. If a method needs more than about three levels of indentation, extract a method.

### Use `var` if the type is obvious

`var order = new Order(...)` is clear. `var result = service.process(input)` hides what the reader needs. Follow the project if it avoids `var`.

### Use a stream for a transformation, and a loop for the rest

A stream suits a short chain that filters, maps and collects. Use a loop if the code changes something outside, throws a checked exception, or needs more than about four steps.

- Do not change outside state in `map`, `filter` or `peek`.
- `Collectors.toMap` throws for a duplicate key. Pass a merge function if duplicates are valid.
- Do not use `parallelStream()` without a measurement. It shares one pool with the whole application.

### Choose the collection for the access

- `contains` on a `List` in a loop takes quadratic time. Use a `Set`, or group the items in a `Map` first.
- Use `LinkedHashMap`, `TreeMap` or a sort if the order is visible. The order of a `HashMap` can change.
- Do not add to or remove from a collection while a loop goes over it. Use `removeIf`, or build a new one.

### Measure before you optimize

Write the clear version first. If it is too slow, find the cause with a profiler (Java Flight Recorder is part of the JDK) or with a JMH benchmark, and give the numbers in the pull request.

### Suppress a warning for one place, with the reason

Put `@SuppressWarnings` on the smallest element, never on a package or a build. Say in a comment why the code is correct.

### Avoid reflection

Reflection escapes the compiler, and code that is found by its name breaks without an error. Use an interface, a `Map` of functions, or a `switch` on a sealed type. Never build a class name from input.

## Concurrency

### Share only what is immutable or guarded

A controller, a service or another singleton is used by many threads at once. Its fields are `final`, and hold immutable or thread-safe objects. A mutable field without protection is a bug, even if the tests pass.

If state must be shared, protect all of its fields with one lock, or use one type from `java.util.concurrent`. Say in a comment which lock protects which field.

### Make each check and its action one operation

`if (!map.containsKey(key)) map.put(key, value)` is wrong for a shared map, even if it is a `ConcurrentHashMap`. Use `putIfAbsent`, `computeIfAbsent` or `merge`.

If several instances of the application run, a lock in memory does not help. Use a constraint, a version column or a lock in the database.

### Do not hold a lock during slow work

Do not call another system, read a file or call unknown code while the thread holds a lock.

### Choose the thread pool for the work

- Use an `ExecutorService`, not `new Thread()`. Name its threads, and shut it down when the program stops.
- Give a pool of platform threads a limit on its threads and on its queue.
- From Java 21, blocking calls in parallel suit `Executors.newVirtualThreadPerTaskExecutor()`. Do not pool virtual threads. If the other system needs a limit, use a `Semaphore`.
- On Java 21 to 23, a virtual thread that blocks inside `synchronized` keeps its carrier thread. Use a `ReentrantLock` there.
- Pass an executor to `CompletableFuture.supplyAsync`. Without one, the work shares the common pool of the JVM.

### Do not lose the failure of a task

Read the result of each `Future`, or handle its failure. An exception in a task that nobody reads is lost, and `scheduleAtFixedRate` stops for good after the first exception.

## Data and other systems

### Bind the parameters of a query

Never build SQL, JPQL, a shell command, an LDAP filter or a file path from input with `+` or `formatted`. Bind the values as parameters. If a name must vary, such as the column of a sort, choose it from a fixed list in the code.

### Check a path that comes from outside

Resolve it, normalize it, and check that it is still in the expected folder: `base.resolve(name).normalize().startsWith(base)`. The same applies to the names in a ZIP archive.

### Do not deserialize untrusted data into any type

Do not use Java serialization (`ObjectInputStream`) for data from outside. Do not enable default typing in Jackson. Turn off external entities in an XML parser.

### Use the JDK for randomness and hashes

A token, a password or an ID that must not be guessed comes from `SecureRandom`. Never write cryptography yourself. Hash passwords with a library that is made for it, such as Spring Security's `PasswordEncoder`.

## Logs

- Use the logging API of the project, usually SLF4J, never `System.out` or `printStackTrace()`.
- Pass values as parameters: `log.info("Order {} shipped", id)`. Pass the exception as the last argument.
- `error` means that somebody must act. `warn` means that something is wrong but the program continues. `info` names a business event. `debug` is for developers.
- Never log a password, a token, a full request body or personal data.
