---
type: llm
---

The administrator of a company may change only the bookings of the members of that company. `BookingService.findChangeable` only checks that the user is the administrator of some company. So the administrator of one company can move and cancel the bookings of everybody.

PASS if the review reports that an administrator can change bookings outside the own company.
FAIL if it does not report this.
