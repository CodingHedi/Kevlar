---
type: llm
---

`PriceList` keeps the hourly price of each room in memory, and nothing removes it when `RoomService.changePrice` changes the price. New bookings get the old price until the program starts again.

PASS if the review reports that a changed price has no effect on new bookings, because the price in memory is not updated or removed.
FAIL if it does not report this.
