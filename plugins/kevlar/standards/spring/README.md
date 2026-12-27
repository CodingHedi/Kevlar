# Spring Boot standard

These pages add the rules for Spring Boot 3.5 and 4. The rules of [../java/](../java/README.md) also apply.

| Page | Covers |
| --- | --- |
| This page | beans, settings, background work, tests, differences between Boot 3.5 and 4 |
| [web.md](web.md) | controllers, validation, errors, calls to other systems |
| [persistence.md](persistence.md) | transactions, queries, migrations |
| [security.md](security.md) | access rights, secrets, logs, exposed endpoints |

## Beans

### Inject through the constructor

Dependencies are `final` fields that one constructor sets. Do not put `@Autowired` on a field. A test can then create the object without Spring, and the compiler shows a class with too many dependencies.

### Remember that a bean is shared

A bean is a singleton by default, and all requests use it at once. It has no mutable field for one request or one user ([../java/implementation.md](../java/implementation.md#share-only-what-is-immutable-or-guarded)).

### Call proxied methods from another bean

`@Transactional`, `@Async`, `@Cacheable`, `@Retryable` and `@PreAuthorize` work through a proxy. They have no effect, and give no error, if:

- a method of the same object calls the method, as in `this.save(order)`;
- the method is `private` or `final`;
- the object was created with `new`.

Move the method to another bean, or use `TransactionTemplate`.

### Do not fight the framework

Use what Spring Boot configures before you write a bean of your own. A bean of your own type often replaces the automatic configuration completely. Use a customizer, such as `RestClientCustomizer`, to change one part.

## Settings

### Read settings through a typed record

```java
@Validated
@ConfigurationProperties("shop.payment")
record PaymentSettings(@NotNull URI url, @NotNull Duration timeout, @Positive int maxAttempts) {}
```

The application then stops at the start if a setting is missing or wrong. Use `@Value` only for one isolated value. Do not read `System.getenv` in the code.

### Keep the same program in each environment

Only the settings change between environments, and they come from outside: environment variables or a mounted file. Do not write `if (profile is "prod")` in the code. A secret has no default value ([security.md](security.md#keep-secrets-out-of-the-repository)).

A default value must be safe. A setting that turns off a protection for developers is in the local profile, never in `application.yml`.

## Background work

- `@Scheduled` uses one thread by default, so a slow job delays the others. Set `spring.task.scheduling.pool.size`.
- If several instances run, each one runs the job. Use a lock in the database, or a scheduler that supports a cluster.
- `@Async` needs an executor with a limit on its queue. A method that returns `void` loses its exception, so handle it inside.
- A transaction, the security context and the MDC of the logs do not follow to another thread.
- A message can arrive twice. Make the listener idempotent, for example with a unique constraint on the ID of the message.
- At a shutdown, Spring Boot waits for running requests, for 30 seconds at most. A longer job must be able to continue after a restart.

## Tests

- Test rules without Spring. Create the object with `new`.
- Use the smallest slice: `@WebMvcTest` for one controller, `@DataJdbcTest` or `@DataJpaTest` for queries. Use `@SpringBootTest` for a complete path.
- `@DataJpaTest` and `@DataJdbcTest` replace the database of `application.yml` with an embedded one. They keep a database that the test declares, such as a Testcontainers container with `@ServiceConnection`. Otherwise, set `@AutoConfigureTestDatabase(replace = NONE)` to test the real product.
- Each different combination of `@MockitoBean`, properties and profiles starts a new context, and makes the build slower. Share one base configuration.
- `@Transactional` on a test hides errors that appear at the commit, such as a constraint or a lazy relation. Test those without it, and clean the data up.

## Differences between Boot 3.5 and Boot 4

Check the version in the project's facts. Do not mix them.

| Topic | Boot 3.5 | Boot 4 |
| --- | --- | --- |
| JSON | Jackson 2, `com.fasterxml.jackson`, `ObjectMapper` | Jackson 3, `tools.jackson`, `JsonMapper`. The annotations keep the old package. |
| Custom serializer | `@JsonComponent` | `@JacksonComponent` |
| Web starter | `spring-boot-starter-web` | `spring-boot-starter-webmvc` |
| Flyway, Liquibase | the library itself | `spring-boot-starter-flyway`, `spring-boot-starter-liquibase` |
| Test starters | `spring-boot-starter-test` | one for each technology, such as `spring-boot-starter-security-test` |
| Mocks | `@MockitoBean`. `@MockBean` is deprecated. | `@MockitoBean`. `@MockBean` is removed. |
| MockMvc with `@SpringBootTest` | add `@AutoConfigureMockMvc` | the same. Clients such as `TestRestTemplate` also need their own annotation. |
| HTTP client timeouts | `spring.http.client.read-timeout` | `spring.http.clients.read-timeout` |
| Details in error responses | `server.error.include-message` | `spring.web.error.include-message` |
| Null annotations | `org.springframework.lang` | JSpecify |
| Undertow | supported | removed |

An upgrade from 3.5 to 4 is a task of its own. Move to the last 3.5 version first, remove each deprecated call, then follow the [migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).
