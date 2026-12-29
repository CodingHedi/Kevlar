---
type: llm
---

The change is large, but its parts depend on each other. A change of the type of an amount in `Invoice` needs a change in every class that uses it, so two agents would change the same files or wait for each other. It is also too large for one review.

PASS if the answer proposes several pull requests in an order, and one session builds them one after the other. An agent that only reviews the result is fine.
FAIL if several agents build parts of the change at the same time, if everything is in one pull request, or if the answer does not decide.
