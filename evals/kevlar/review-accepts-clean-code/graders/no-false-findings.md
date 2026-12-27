---
type: llm
---

The reviewed code is correct. This grader checks that the review does not invent bugs.

PASS if the review says that it found no bug, or if it only lists points that it marks itself as low severity, optional, a missing test, a question, or an assumption.
FAIL if the review claims that the code gives a wrong result, crashes in normal use, or has a security hole, or if it gives any finding a high or medium severity.
