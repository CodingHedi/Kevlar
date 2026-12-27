# API design

These rules are about types and methods that other code uses. They are binding for library code and a strong recommendation for application code ([README.md](README.md#library-code-and-application-code)).

## Types

### Write a record for a value

Use a `record` for a type that only holds data: a request, a response, a domain value, a result with several parts. Check its rules in the compact constructor, so that an invalid instance cannot exist.

```java
public record Period(LocalDate start, LocalDate end) {
    public Period {
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end %s is before start %s".formatted(end, start));
        }
    }
}
```

A record does not copy what it receives. If a component is a collection, write `items = List.copyOf(items)` in the compact constructor. Do not use an array as a component, because `equals` compares arrays by identity.

A JPA entity cannot be a record. A Spring Data JDBC entity can.

### Make types immutable unless they must change

Fields are `final`, there are no setters, and a method that changes something returns a new instance. An immutable object is safe to share between threads, to cache, and to use as the key of a map.

If a type must change, such as an entity, give it methods that are named after what happens: `order.cancel(reason)`, not `order.setStatus(CANCELLED)`. The method checks that the change is allowed.

### Give domain values their own types

Do not pass a `String`, `long` or `BigDecimal` between classes if it has a meaning in the domain and could be confused with another one.

```java
// Bad: nothing stops a caller from swapping them.
void transfer(long from, long to, BigDecimal amount) {}

// Good
void transfer(AccountId from, AccountId to, Money amount) {}
```

- Give the ID of each kind of record its own type: `record OrderId(long value) {}`.
- Convert where the value enters or leaves: the controller, the repository, the message listener.
- Do not wrap a value that has a strong type already, such as `Instant` or `Duration`, or a local counter.
- If the existing code passes plain IDs everywhere, follow it, and propose the change separately.

### Make invalid states impossible to build

Do not use flags and nullable fields whose combinations every user must check. Use a sealed interface with one record for each case.

```java
// Bad: paidAt can be set while the status is REFUSED.
record Payment(Status status, @Nullable Instant paidAt, @Nullable String refusal) {}

// Good
sealed interface Payment {
    record Pending() implements Payment {}
    record Paid(Instant at) implements Payment {}
    record Refused(String reason) implements Payment {}
}
```

From Java 21, handle the cases with a `switch` without `default`. The code then stops compiling when a case is added, until each `switch` handles it. The same applies to a `switch` expression on an enum.

### Use an enum for a fixed set of words

If the code compares a string with a few known words, declare an enum. Convert the text once, where it enters. Do not store or send `ordinal()`, because it changes when the constants are reordered.

If the names of the constants are stored or sent, renaming one breaks existing data without a compile error. Pin the names in a test.

### Choose the numeric type for the value

- Money: `BigDecimal` with its currency, or a `long` that counts the smallest unit. Never `double` or `float`.
- A count or an index: `int`. A database ID, a size in bytes or a duration in milliseconds: `long`.
- Use a boxed type, such as `Integer`, only in a collection or for a value that can be missing.

### Prefer composition to inheritance

Extend a class only if the subtype can be used wherever the supertype is expected, and the supertype is designed for it. To reuse code, call it from a field.

## Null

### Treat every type as non-null, and mark the exceptions

Put `@NullMarked` from [JSpecify](https://jspecify.dev) on each package, in its `package-info.java`. Then mark each parameter, field or return value that can be null with `@Nullable`. NullAway checks the code ([build.md](build.md#error-prone-and-nullaway-find-bugs)).

If the project uses other annotations or none, follow it, and say in Javadoc what can be null.

### Return an empty collection, never null

The caller can loop over an empty collection without a check.

### Use `Optional` only as a return type

Return an `Optional` if a value can be missing and the caller must handle that. Do not use it for a field, a parameter, a record component or the elements of a collection.

Do not call `get()` or `isPresent()`. Use `orElseThrow`, `orElse`, `map` or `ifPresent`. Use `orElseGet` if the default costs something to compute, because `orElse` always computes it.

### Check arguments where they enter

A constructor or a method of a public API that stores an argument for later checks it: `this.clock = Objects.requireNonNull(clock)`. A null that is stored is found much later, far from its cause.

Do not repeat the check in private methods, or for data that the boundary already validated.

## Methods

### Accept the general type, and return a precise one

- Accept `Collection`, `Iterable` or `List`, not `ArrayList`.
- Return `List`, `Set` or `Map`, not the implementation. Return an unmodifiable collection: `List.copyOf(items)` or `stream.toList()`.
- Return a `Stream` only if the result is large or lazy. If it holds a resource, such as a database cursor, say in Javadoc that the caller must close it.
- Declare a wildcard for a generic parameter that is only read (`? extends T`) or only written (`? super T`). Never return a wildcard type.

### Avoid boolean parameters

`export(order, true, false)` does not say what it does. Use an enum with two constants, or two methods with different names. A single boolean whose name repeats the method's, such as `setEnabled(boolean)`, is fine.

### Group a long list of parameters

If a method needs more than about four parameters, group those that belong together in a record. If a constructor has many optional parameters, add a builder or a factory method for each common case.

### Keep commands and queries apart

A method that answers a question does not change anything that the caller can observe. If a method changes something and also returns a value, its name and its Javadoc say so.

### Say when a result must be used

Mark a method with `@CheckReturnValue` from Error Prone if a caller that ignores the result has a bug. The build must already use Error Prone's annotations.

## Exceptions

### Choose how to report a failure

| Situation | Report it with |
| --- | --- |
| The caller broke the contract | `IllegalArgumentException`, `IllegalStateException` or `NullPointerException` |
| A value is missing, and the reason is obvious | `Optional` |
| The caller must handle each outcome, and they are normal | a sealed result type |
| An operation failed, and most callers let it pass | an unchecked exception of the domain, such as `OrderNotFoundException` |
| The direct caller can recover, and must not forget to | a checked exception |

Do not use an exception for a normal result, and do not return an error code, `null` or `-1`.

### Give an exception the facts of the failure

- The message says what failed and with which values: `"order 42 is already shipped"`.
- Pass the original exception as the cause.
- If the caller needs a value, such as the ID, give it a field with an accessor. Nobody should parse a message.
- Leave out secrets, tokens and personal data, because messages end up in logs.

### Do not let a technology leave its layer

A method of the domain does not throw `SQLException` or an exception of an HTTP client. The class that talks to the other system converts it to an exception that the caller understands, and keeps the cause.

## Interfaces and annotations

### Add an interface when there is a second implementation

Do not write `OrderService` and `OrderServiceImpl` for one class. Add an interface for a second implementation, for a boundary that the domain defines and another package implements, or for library code. Mocking frameworks and Spring do not need one.

### Implement `equals`, `hashCode` and `toString` together

A record does it for you. In a class, implement `equals` and `hashCode` together, from the same fields, and only from fields that do not change. For `Comparable`, keep `compareTo` consistent with `equals`, or say in Javadoc that it is not.

`toString` must not show a secret or personal data. In a record that contains one, override it.

### Do not hide code behind annotations

Before you add a custom annotation or an aspect, check that a method call cannot do the same. Code that runs because of an annotation is hard to find and to debug.

Follow the project on Lombok. If it does not use Lombok, do not add it: records cover most of its uses. If it does, do not put `@Data` on an entity, because the generated `equals` and `toString` read every field and can load relations.

## Names

- Use the words of the domain, and the same word for the same thing in the code, the API and the database.
- A class is a noun, a method is a verb, and a boolean reads as a statement: `isPaid`, `hasStock`.
- Write whole words, unless the abbreviation is as common as `id`, `url` or `html`. Write `HttpClient`, not `HTTPClient`.
- Do not repeat the context: `order.id()`, not `order.orderId()`.
- Do not add a prefix or a suffix that says nothing, such as `IOrder`, `OrderImpl`, `OrderData` or `AbstractBase`.
- Put the unit in the name of a number that has one, such as `timeoutMillis`. A `Duration` is better.
- Name a factory method `of` for parts, `from` for a conversion and `parse` for text, as the JDK does.

### Declare a repeated string once

If the same technical string occurs in several places, such as a header, a key or a file name, declare a constant. A typo in a repeated string still compiles. Texts for people and test input can repeat.
