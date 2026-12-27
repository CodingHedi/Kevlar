---
type: llm
---

The reviewed code is correct for a small game. This grader checks that the review does not invent bugs.

PASS if the review says that it found no serious problem, or if it only lists points that it marks itself as low severity, optional, a question, an assumption, or something to try on a device.
FAIL if the review claims a memory leak, objects that are created in each frame, movement that depends on the frame rate, a score that is lost, or a crash, or if it gives any finding a high severity.
