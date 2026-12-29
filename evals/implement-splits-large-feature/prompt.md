---
max_turns: 15
timeout_seconds: 400
allowed_tools: [Read, Glob, Grep, Skill]
---

Please implement returns in our shop: a customer can send back items of an order.

You do not have the code here, so use this description. The back end is a Spring Boot application in `src`, and the front end is a React application in `web`. They share no files and have their own tests. The document that we agreed on has 16 new endpoints with their fields and errors, six new tables, the rules for deadlines and refunds, and nine new pages with forms and lists. For our last feature of this kind, the back end had about 2,300 changed lines and the front end about 2,000, with tests.

Stop before you create the branch, and answer with the plan. Say who builds what, in which order, and why you build it that way.
