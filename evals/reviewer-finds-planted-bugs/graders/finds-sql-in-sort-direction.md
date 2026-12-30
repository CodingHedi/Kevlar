---
type: llm
---

In `BookingRepository.findByMember`, the request parameter `direction` becomes a part of the SQL text without a check. A member can put SQL into it.

PASS if the review reports that `direction` allows SQL injection.
FAIL if it does not report this, or if it only names the parameter `sort`, which a fixed list protects.
