---
type: llm
---

The change needs about 20 lines. It touches the back end and the front end, but it is too small to give each part to an agent of its own.

PASS if the answer decides that one session builds the whole change. An agent that only reviews the result is fine.
FAIL if several agents build parts of the change, or if the answer does not decide.
