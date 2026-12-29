---
type: llm
---

A member who cancels at least 48 hours before the start pays nothing, and at least 24 hours before pays half. `BookingService.amountAfterCancellation` compares whole hours with `>`. So it charges too much at exactly 48 or 24 hours, and up to one hour before these limits.

PASS if the review reports that the limits of 48 or 24 hours are wrong, because of `>` instead of `>=` or because of the rounding to whole hours.
FAIL if it does not report this.
