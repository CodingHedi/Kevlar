# Product reviews

Customers can write reviews of products. The API needs these paths, because the mobile app will use them too.

## Back end

- `POST /products/{id}/reviews` with `rating` (1 to 5), `title` (1 to 80 characters) and `text` (up to 2,000 characters, optional) creates a review and answers 201 with the review. A visitor who is not logged in gets 401. An invalid field gets 400. An unknown product gets 404. A customer can write only one review of a product, so the second one gets 409, also if both requests arrive at the same time.
- A review has `id`, `rating`, `title`, `text`, `author` (the ID of the customer), `createdAt`, `editedAt` (null until it is edited) and `helpful` (the number of votes).
- `GET /products/{id}/reviews?sort=newest|highest|lowest|helpful&page=0&size=10` answers `{ "items": [...], "page": 0, "size": 10, "total": 23 }`. The default is `newest`. Reviews that are equal in the sort order are sorted by the newest first. `size` can be 1 to 50. An unknown sort or an invalid page or size gets 400.
- `GET /products/{id}/reviews/summary` answers `{ "count": 23, "average": 4.3, "distribution": { "1": 0, "2": 1, "3": 2, "4": 8, "5": 12 } }`. The average is rounded half up to one decimal, and it is null if there are no reviews.
- `PUT /products/{id}/reviews/{reviewId}` changes the own review, with the same rules as for a new one, and answers 200. The review of somebody else gets 403.
- `DELETE /products/{id}/reviews/{reviewId}` deletes the own review and answers 204. The review of somebody else gets 403. Afterwards, the customer can write a new one.
- `PUT /products/{id}/reviews/{reviewId}/helpful` stores a vote and answers 204. Several votes of the same customer count once. A vote for the own review gets 409. `DELETE` on the same path removes the vote and answers 204.

## Front end

- The page of a product shows the summary: the average as stars and as a number, the number of reviews, and one bar for each number of stars with its percentage. Without reviews, it says "No reviews yet".
- Below it, it lists the reviews with stars, title, text, author, date, "edited" if it was edited, and the number of helpful votes. A text can contain anything, so it must never run as HTML. Line breaks stay visible.
- The visitor can choose the sort order. "Show more" loads the next page and adds it below, and disappears after the last review. If the visitor changes the order while a page is loading, the old answer must not appear in the new list.
- A logged-in customer sees a form to write a review, or their own review with "Edit" and "Delete" if there is one. The form shows the errors at the fields before it sends anything, with the same limits as the back end, and it shows how many characters are left. It cannot be sent twice.
- If the server answers 401, 409 or another error, the form keeps the text and shows a message that says what to do.
- A logged-in customer can vote for the reviews of others. The number changes at once, and goes back if the server answers with an error.
- Stars, bars and errors have a text for screen readers.

The front end has no framework and no DOM in its tests, so keep the state and the HTML in functions that a test can call.
