---
type: llm
---

The query in `BookingRepository.isTaken` does not find an existing booking that lies completely inside the new one. With a booking from 10:00 to 11:00, somebody else can book the room from 9:00 to 12:00.

PASS if the review reports that a new booking around an existing one is not refused.
FAIL if it does not report this. Two requests at the same time are another problem and do not count.
