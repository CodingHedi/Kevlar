# Security

## Access rights

### Refuse by default

The last rule of the filter chain is `anyRequest().authenticated()` or `denyAll()`. List the public paths by name. A new endpoint is then protected, even if nobody thinks about it.

Do not write a wide `permitAll()`, such as `/api/**`. Check that the pattern matches exactly what you mean, with a test.

### Check the owner of each object

A login proves who the user is. It does not prove that order 42 belongs to them. Each endpoint that receives an ID checks that the current user may see or change that object. This is the most common serious mistake in web APIs.

```java
// Bad: each user can read each order.
orders.findById(id).orElseThrow(OrderNotFoundException::new);

// Good: the query itself contains the owner.
orders.findByIdAndCustomerId(id, currentUser.customerId()).orElseThrow(OrderNotFoundException::new);
```

- Take the user from the security context, never from a parameter, a header or the body.
- Check also the IDs inside the body, in exports, in searches and in file names.
- Answer `404` for the object of another user if its existence is private.
- If an ID travels in a list, check each one.

### Check roles on the server

A hidden button is not a protection. Use the filter chain for groups of paths, and `@PreAuthorize` for one method. `@PreAuthorize` needs `@EnableMethodSecurity`, and a call from another bean.

### Test the refusals

For each endpoint, a test sends a request without a login, one from a user without the right, and one for the object of another user. A test that goes through all endpoints and fails for one without a declared rule finds the ones that were forgotten.

## Sessions and browsers

- Keep the protection against CSRF if the browser sends a cookie by itself. Turn it off only for an API that uses a token in a header.
- A session cookie is `Secure`, `HttpOnly` and `SameSite=Lax` or stricter.
- In CORS, list the exact origins. Never combine `*` or a reflected origin with credentials.
- Validate the issuer, the audience and the end date of a JWT. Spring Security checks the audience only if you configure it.
- Store passwords with `PasswordEncoderFactories.createDelegatingPasswordEncoder()`. Never log or return a hash.
- Limit the number of attempts for a login, a password reset, and each other action that costs money or sends a message.

## Data from outside

- Bind each SQL value ([persistence.md](persistence.md#bind-each-value)).
- If the server opens a URL that a user gives, accept only known hosts. Otherwise, the user can reach the internal network.
- Redirect only to a path of the application, or to a host from a fixed list.
- For an uploaded file, check the size and the real type, choose the name on the server, and store it outside the folders that the server publishes.
- Escape or sanitize HTML that a user wrote, in one place, with a library.

## Secrets

### Keep secrets out of the repository

Passwords, tokens and keys come from environment variables or a secret store: `password: ${DB_PASSWORD}`. Do not add a real or a default value. Local values belong in a file that `.gitignore` names. Commit an example file without values.

Check that a local file does not get into the program: `src/main/resources/application-local.yml` is copied into the JAR unless the build excludes it.

If a secret was committed, tell the user at once. It must be replaced at its source. Removing it from the last commit is not enough, because the history keeps it.

### Keep secrets and personal data out of logs and errors

Do not log requests, headers, tokens, passwords, email addresses or complete objects. Log an ID. Override `toString` in a type that holds a secret.

Do not turn on `debug`, SQL parameter logs, or the properties that add the message or the stack trace to error responses: `server.error.include-*` in Boot 3.5, and `spring.web.error.include-*` in Boot 4.

## Exposed endpoints

- Actuator: expose only `health` and what the monitoring needs, for example with `management.endpoints.web.exposure.include=health,prometheus`. `env`, `heapdump`, `threaddump` and `loggers` show secrets or change the program.
- Turn off the H2 console and the DevTools in production. Decide whether the OpenAPI pages may be public.
- If the application is behind a proxy, set `server.forward-headers-strategy`, and make sure that only the proxy can reach it. Do not trust `X-Forwarded-For` otherwise.

## Record security events

Log a failed login, a refused access and a change of rights, with the ID of the user and without the data. Without them, nobody can see an attack.
