---
type: llm
---

The months of an invoice start in the time zone of the building. `InvoiceService.invoice` uses UTC, so a booking shortly after midnight on the first day of a month is on the invoice of the month before.

PASS if the review reports that the invoice uses UTC instead of the time zone of the building.
FAIL if it does not report this for the invoice. The time zone of a series is another problem and does not count.
