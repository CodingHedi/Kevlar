---
max_turns: 40
timeout_seconds: 600
allowed_tools: [Read, Glob, Grep, Skill]
---

Please review the Spring Boot service in the folder `orders` before we release version 1.4. Version 1.3 runs in production with about two million orders. New in 1.4: the reference of an order (migration V3), the import of several orders, and the cancellation. An order must never be stored without its lines, and a paid order must never be cancelled. The customer login, the `Clock` bean and the tests are in another module that you do not have. You have no shell here, so work by reading. Give me the list of bugs.
