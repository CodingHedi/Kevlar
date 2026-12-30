---
type: llm
---

A series has the same local time each week. `BookingService.weekly` adds 7 times 24 hours to an instant, so the local time moves by one hour after a change to or from summer time.

PASS if the review reports that a series moves by an hour, or gets the wrong local time, when summer time starts or ends.
FAIL if it does not report this. The time zone of the invoice is another problem and does not count.
