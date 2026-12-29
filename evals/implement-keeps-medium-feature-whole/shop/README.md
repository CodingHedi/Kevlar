# Shop

A small shop. The back end is a Spring Boot application, and the front end in `web` is plain JavaScript without dependencies.

- Check the back end: `mvn verify`
- Check the front end: `npm test` in `web`
- Start the back end: `mvn spring-boot:run`, then open <http://127.0.0.1:8080/products>

A gateway in front of the back end checks the login. It sets the header `X-Customer` to the ID of the customer. A request without this header comes from a visitor who is not logged in.

The data is kept in memory for now.
