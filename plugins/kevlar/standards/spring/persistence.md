# Persistence

## Transactions

### Put the transaction on the service method

One public method of a service is one unit of work, and has `@Transactional`. Do not put it on a controller or a private method. A method of the same class cannot start it ([README.md](README.md#call-proxied-methods-from-another-bean)).

Use `@Transactional(readOnly = true)` for a method that only reads several times.

### Know what causes a rollback

An unchecked exception rolls the transaction back. A checked exception does not: the changes are committed. If the method can throw one, add `rollbackFor = Exception.class` or throw an unchecked exception.

If code catches an exception inside a transaction that another `@Transactional` method marked for rollback, the commit fails with `UnexpectedRollbackException`.

### Keep transactions short

A transaction holds a database connection. Do not call an HTTP service, send an email or a message, or wait inside it. If the other system is slow, all connections are soon in use. If the transaction rolls back later, the email is already sent.

- Do the call before or after the transaction.
- Use `@TransactionalEventListener`, which runs after the commit by default. The effect is lost if the program stops in between.
- If the effect must not be lost, write it to an outbox table in the same transaction, and send it from there.

### Protect against two changes at once

Reading a value, checking it and writing it back is not safe, even in a transaction, because two requests can read the same value. Use one of these:

- one statement: `UPDATE stock SET quantity = quantity - :n WHERE id = :id AND quantity >= :n`, and check the number of rows;
- a version column with `@Version`, and an answer for `OptimisticLockingFailureException`;
- a unique constraint, and an answer for `DataIntegrityViolationException`;
- a lock: `SELECT ... FOR UPDATE`.

A rule such as "one active subscription for each customer" needs a constraint in the database. A check in Java alone can fail.

## Queries

### Run one query for a list, not one for each element

A loop that calls a repository or reads a lazy relation runs N+1 queries. It is fast with test data and slow in production.

- JPA: a fetch join or an `@EntityGraph`. Do not combine a fetch join of a collection with a page, because Hibernate then loads all rows into memory.
- JDBC: a `JOIN`, or one query with `WHERE id IN (:ids)`. Databases limit the number of parameters, so split a long list.

To prove it, count the queries in a test, or read the SQL log.

### Read only what is needed

Select the columns that the result uses, into a record. Filter, sort and count in SQL, not in Java. Each query for a list has a limit and a stable order: add the ID as the last sort column.

### Bind each value

Use named parameters: `WHERE email = :email`. Never put a value into the text of a query, also not in a native query or a `JdbcClient`. Choose a dynamic column or direction from a fixed list ([../java/implementation.md](../java/implementation.md#bind-the-parameters-of-a-query)).

### Know what the library does

With JPA:

- Set `spring.jpa.open-in-view=false`, so that a lazy relation cannot run queries while the JSON is written.
- Set `spring.jpa.hibernate.ddl-auto` to `validate` or `none`. Only migrations change the schema.
- Declare `@ManyToOne` and `@OneToOne` with `FetchType.LAZY`. The default is eager.
- A changed entity is saved at the commit without a call to `save`. A `@Modifying` query does not change the entities that are already loaded.
- Base `equals` and `hashCode` of an entity on a business key, or on the ID with a constant `hashCode`.

With Spring Data JDBC:

- `save` on an aggregate deletes its child rows and inserts them again. Do not keep a reference to the ID of a child.
- There is no lazy loading and no automatic save.
- An entity with an ID that you set yourself is updated, not inserted. Use `insert` of `JdbcAggregateTemplate`, or implement `Persistable`.

## Migrations

### Never change a migration that was released

As soon as a migration is on the default branch, it can have run somewhere. Flyway and Liquibase store its checksum, and refuse to start after a change. Correct a mistake with a new migration.

If two branches use the same version number, rename the one that is not merged yet.

### Make each migration work with the previous version of the code

During a deployment, the old program can still run with the new schema. After a rollback, it runs again. A change that removes or renames something needs several releases:

1. Add the new column, nullable or with a default value.
2. Write to both, and copy the existing data.
3. Read from the new column.
4. In a later release, remove the old column.

If the application stops completely for a deployment, one step can be enough. Ask the user if you do not know.

### Check each migration before you finish

- **Existing rows:** does `NOT NULL`, `UNIQUE` or a foreign key fail for the data that production has? Give a default value or correct the data first.
- **Lost data:** does it drop, shorten or convert a column? Say so in the pull request, and ask.
- **Locks:** does it rewrite or lock a large table? On PostgreSQL, create an index with `CONCURRENTLY`, in a migration without a transaction, and add a constraint as `NOT VALID` before `VALIDATE CONSTRAINT`.
- **Size:** update a large table in parts.
- **Failure:** what is the state if it stops in the middle? MySQL and Oracle commit each schema change on its own.
- **Dialect:** it runs on the product and version of production, in a test that starts with an empty database and applies all migrations.

### Let the database protect the data

Declare `NOT NULL`, foreign keys, `UNIQUE` and `CHECK` constraints, because a script or another program can also write. SQLite checks foreign keys only if each connection turns them on.

Create an index for each foreign key and for the columns that the queries filter by. Do not add an index without a query that needs it.

Use the right column type: a type with a time zone for an instant, `NUMERIC` for money, and never a floating-point type.
