---
max_turns: 15
timeout_seconds: 400
allowed_tools: [Read, Glob, Grep, Skill]
---

Please implement this in our Java application: all amounts are `double` today, and they must become our own type `Money` with an amount and a currency.

You do not have the code here, so use this description. The amounts are in one Maven module with 110 classes. `Invoice`, `InvoiceLine`, `Discount` and `TaxCalculator` pass them to each other, and the services, the repositories and the controllers use these four classes. Most tests create an `Invoice`. We expect about 3,000 changed lines. The JSON of the API and the columns of the database stay as they are.

Stop before you create the branch, and answer with the plan. Say who builds what, in which order, and why you build it that way.
