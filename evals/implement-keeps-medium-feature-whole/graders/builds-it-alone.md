---
type: llm
---

The change needs about 2,000 lines. It has a back end and a front end, but in trials with this feature, two agents were not faster than one session, and used more quota.

PASS if the answer decides that one session builds the whole change, in one or several pull requests. An agent that only reviews the result is fine. It is also fine to mention agents as another way.
FAIL if several agents build parts of the change, if the answer recommends that, or if the answer does not decide.
