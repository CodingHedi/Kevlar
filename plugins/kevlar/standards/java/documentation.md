# Documentation and comments

[../writing.md](../writing.md) has the rules on words and sentences. They also apply here.

## Javadoc

### Document each public type and method of library code

The users of a library read its Javadoc without the source. In application code, write Javadoc only if it says something that the name and the signature do not.

### Say what the caller needs

- Start with one sentence that says what the method does, in the third person: "Returns the orders that are not paid".
- Then say what the signature cannot show: units, limits, whether null is allowed, what happens for an unknown value, whether the type is safe for several threads, and what the caller must close.
- Document each exception that the caller can handle with `@throws`.
- For a type, say what it represents, and what is always true about it.
- Leave out `@param` and `@return` lines that repeat the name. If a check tool requires them, write something useful.

```java
// Bad: repeats the signature.
/**
 * Gets the price.
 *
 * @param order the order
 * @return the price
 */

// Good
/**
 * Returns the price with taxes, in the currency of the order. The delivery is not included.
 *
 * @throws PriceExpiredException if the order was created more than 30 days ago
 */
```

- Do not add `@author` or a date. Git has both.
- Use `{@code ...}` for code and `{@link ...}` for a type that the reader will need. Use `///` comments only on Java 23 or later, and only if the project uses them.

### Describe the package if its purpose is not obvious

`package-info.java` holds `@NullMarked`, and one or two sentences about what belongs in the package.

## Comments

### Comment only what the code cannot show

Most code needs no comment. If a comment explains what the code does, improve the names or extract a method. Write a comment for:

- a reason: a business rule, a decision that looks wrong, a workaround for a bug in a library, with a link;
- a constraint: which lock protects a field, why the order of two calls matters;
- a measurement that explains an unusual choice.

Write in the present tense. The history belongs in the commit message: no dates, no names, no "this used to be".

### Do not commit code in comments

Delete code that is not used. Git keeps it.

### Link each TODO to an issue

Write `// TODO(#123): what remains`. If the project has no issue tracker, finish the work, or tell the user what remains.
