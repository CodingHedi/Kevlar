# Code organization and formatting

## Modules

### Add a module only for a reason that a package cannot serve

A module here is a Maven module or a Gradle subproject. Start with one. Split it if a part is released or deployed alone, is used by several applications, must not see the dependencies of another part, or needs another Java version or platform.

Each module makes the build slower and adds a file to maintain. Packages and an ArchUnit test ([build.md](build.md#archunit-checks-the-dependencies-between-packages)) can separate the parts of one module.

### Let dependencies point to the domain

The code with the business rules does not depend on the web layer, on the database access, or on the client of another system. Those parts depend on it. There is no cycle between modules or between packages.

This way, a test of a business rule needs no server and no database.

## Packages

### Group packages by feature

The first level below the application's package is the feature: `order`, `invoice`, `customer`. Do not group by technical layer, such as `controllers`, `services` and `repositories`.

```
com.example.shop
  order
    Order.java               the domain
    OrderService.java
    OrderRepository.java     package-private
    OrderController.java     package-private
  invoice
  common                     only what several features really share
```

A change then touches one package, and most classes of a feature can be hidden from the others. If a feature becomes large, split it into subpackages.

In a project that already groups by layer, follow the existing layout.

### Do not create a package for things without a home

Do not add `util`, `helper`, `misc` or `manager` packages and classes. Put a method in the type that it is about, or in a class that is named after its topic, such as `Iban` or `DateRanges`.

## Files and types

### Give each type the smallest visibility

A type is package-private unless another package uses it. A field is `private`. A method is `private` or package-private unless it belongs to what the type offers.

What is not visible can change without a search for its users.

### Make a class `final` unless it is designed to be extended

A class that is extended needs a documented contract for its subclasses. If the framework must create a subclass, as Spring does for a class with `@Transactional` or `@Configuration`, leave it open.

### Put one top-level type in each file

A small type that only serves one other type can be nested in it. Declare it `static`, unless it needs the instance around it.

### Order members from the outside to the inside

Constants, fields, constructors, public methods, then private methods in the order in which they are called. Keep overloads together. A reader then meets what the type offers first.

### Keep code in another language readable

A short SQL statement or JSON document is a text block. If it is longer than about 20 lines, put it in a resource file, so that editors and tools recognize its language. Test input can stay inline.

## Imports

- Do not use wildcard imports, because they hide where a name comes from.
- Use static imports for assertions, for test helpers, and for a constant whose name is clear alone. Elsewhere, write `Type.method()`.
- Do not write a qualified name in the code, unless two types have the same name.

## Formatting

A formatter decides, and nobody discusses it in a review. The default is google-java-format with 4 spaces (its AOSP style), which Spotless applies to the files that a change touches ([build.md](build.md#spotless-formats-the-changed-files)).

If the project has another formatter, or only an `.editorconfig`, follow it.

- Do not format code that the change does not touch, because it hides the real change.
- Do not split a string that a user or a log shows, so that a search finds it.
- Write an invisible or ambiguous character as an escape: `\u00A0` for a no-break space.
