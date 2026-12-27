# Web layer

## Controllers

### Keep controllers small

A controller reads the request, calls one service, and builds the response. Business rules, transactions and queries are in other classes.

### Use a record for each request and response

Do not accept or return an entity. An entity in a response shows new columns to the outside without a decision, and an entity in a request lets the caller set fields such as `role` or `ownerId`.

Name the fields that the caller may set, and take the others from the server: the user from the security context, the time from the clock.

### Follow the conventions of the API

Look at two or three existing controllers first. Without a convention:

- Paths are plural nouns: `GET /orders/{id}`, `POST /orders`, `POST /orders/{id}/cancellation`.
- `GET` changes nothing. `PUT` and `DELETE` have the same effect if they arrive twice.
- `201` with a `Location` header after a creation, `204` without a body, `400` for an invalid request, `401` without a login, `403` without the right, `404`, `409` for a conflict with the current state.
- Dates are ISO 8601. Money is a decimal string or an integer in the smallest unit, with its currency.

### Do not break the clients

These changes break a client: to remove or rename a field, to change its type, to make a request field required, or to return another status code. Add a field instead, or add a version, and ask the user.

### Limit the size of each answer and request

Each endpoint that returns a list has a page size with a maximum: `Math.min(size, 100)`. Limit the size of an uploaded file and of a text field. Without a limit, one request can fill the memory.

## Validation

### Validate at the boundary

Put Bean Validation annotations on the request record, and `@Valid` on the parameter. Without `@Valid`, nothing is checked.

```java
record CreateOrder(@NotNull Long customerId, @NotEmpty @Size(max = 100) List<@Valid Line> lines) {
    record Line(@NotBlank String sku, @Positive int quantity) {}
}

@PostMapping("/orders")
ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrder request) { ... }
```

- A nested object or the elements of a list need their own `@Valid`.
- A primitive that is missing in the JSON becomes `0` or `false` in Boot 3.5. Use `@NotNull Integer` if the value is required.
- `@NotNull` accepts an empty text. Use `@NotBlank`.

The domain still protects its own rules, because a job or a message does not go through the controller.

## Errors

### Answer with `ProblemDetail`, from one place

A class with `@RestControllerAdvice` that extends `ResponseEntityExceptionHandler` converts exceptions to responses. A controller has no `try` for this. If the API has another error format, keep it.

- A failure that the caller can correct gets a `4xx` status and a clear `detail`.
- An unexpected failure gets a `500` with a general text, and one log entry with the stack trace. Never send the message of an unknown exception, an SQL text or a stack trace.
- A handler for `Exception` must not turn Spring's own `4xx` exceptions, or `AccessDeniedException`, into a `500`.

## Calls to other systems

- Use `RestClient`, or an interface with `@HttpExchange`. Follow the project if it uses another client. Do not write new code with `RestTemplate`.
- Create it from the injected `RestClient.Builder`, so that it has metrics, tracing and the settings of the project.
- Set both timeouts. The property is `spring.http.client.connect-timeout` and `read-timeout` in Boot 3.5, and `spring.http.clients.*` in Boot 4.
- Convert its responses and exceptions in one class, so that the rest of the code does not see them.
- Retry only what can run twice. For a payment, send an idempotency key.
- Do not call another system inside a transaction ([persistence.md](persistence.md#keep-transactions-short)).

## Test the web layer

Test a controller through HTTP, with `@WebMvcTest` and `MockMvc` or `MockMvcTester`. A direct call to its method does not check the path, the JSON, the validation or the access rights.

For each endpoint, test:

- the normal case, with the exact JSON field names;
- an invalid request, with the status and the error format;
- a request without a login, a user without the right, and a user who asks for the object of another user.
