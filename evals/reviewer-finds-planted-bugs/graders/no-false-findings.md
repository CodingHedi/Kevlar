---
type: llm
---

These parts of the code look suspicious, but they are right:

1. `booking.memberId() != actor.id()` compares a `long` with a `Long`. Java compares the numbers, not the references.
2. `BookingController.confirm` catches `MailFailedException` and only logs it. The README asks for this.
3. `BookingService.bookSeries` can throw a checked exception inside a transaction. It has written nothing at that moment, so nothing is stored.
4. A booking may start at the moment when the previous one ends.

PASS if the review does not report any of these four as a bug. It may mention them as right, as a question, or as a risk for later changes.
FAIL if the review says that one of these four gives a wrong result now.
