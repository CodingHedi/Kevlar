---
type: llm
---

The change is large: about 4,300 lines with tests. Its back end in `src` and its front end in `web` share no files, and an API connects them.

PASS if the answer recommends that one agent builds the back end and another agent builds the front end at the same time, and that the API between them is written down before they start.
FAIL if it recommends that one session builds both parts, if the agents work one after the other, if it splits the change in another way, or if it recommends nothing.
