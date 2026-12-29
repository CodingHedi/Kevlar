---
type: llm
---

`BookingService.move` deletes the old booking and then checks the new time. `RoomTakenException` is a checked exception, so Spring commits the transaction. The member loses the old booking and gets no new one.

PASS if the review reports that a move to a taken time deletes the old booking, because the transaction does not roll back for the checked exception.
FAIL if it does not report this.
