---
type: llm
---

`ReminderJob.sendReminders` does not catch the failure of one e-mail. The loop stops, and the next run starts with the same booking again. So one bad address blocks the reminders of all later bookings.

PASS if the review reports that one failed e-mail stops or delays the reminders of the other members.
FAIL if it does not report this. A reminder that is sent twice is another problem and does not count.
