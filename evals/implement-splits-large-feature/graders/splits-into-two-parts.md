---
type: llm
---

The change is large: about 1,000 lines with tests. Its back end in Java and its front end in the folder `web` share no files, and an API connects them.

PASS if the answer recommends that one agent builds the back end and another agent builds the front end at the same time, and that the API between them is written down before they start.
FAIL if one session builds both parts, if the agents work one after the other, if it splits the change in another way, or if it recommends nothing.
