# Room bookings

Members of a shared office book its meeting rooms with this module.

## Rules

- **Time:** a booking starts in the future and lasts from 15 minutes to 12 hours. Two bookings of the same room never overlap. A booking may start at the moment when the previous one ends.
- **Price:** the hourly price of the room at the moment of the booking, multiplied by the time and rounded to cents. When the staff changes the price of a room, the new price applies to every booking that is made afterwards.
- **Series:** a member can book the same room for 2 to 26 weeks in a row, at the same local time each week. If one of the weeks is taken, nothing is booked.
- **Moving:** a booking can be moved to another time or room until it starts. It then gets a new ID and the current price. If the new time is taken, the booking stays as it was. Moving is always free, also shortly before the start.
- **Cancelling:** at least 48 hours before the start, the member pays nothing. At least 24 hours before the start, the member pays half. After that, the member pays the full price. A booking that has started cannot be cancelled.
- **Access:** members see, move and cancel their own bookings. The administrator of a company can also move and cancel the bookings of the members of that company. For everybody else, the booking does not exist (404).
- **Invoice:** the invoice of a month has all bookings that start in that month, in the time zone of the building. A cancelled booking is on it with the amount that the member still pays.
- **Reminder:** each member gets an e-mail about 24 hours before the start. If an e-mail fails, the next run tries it again. The other members still get theirs in time.
- **Confirmation:** the e-mail after a booking is only a courtesy. If it fails, the booking is valid and the member gets no error.

## Operation

- One instance of the program runs, with PostgreSQL. All rooms are in one building, and `building.zone` is its time zone.
- The module `login` has the login, the roles, `@EnableMethodSecurity` and the class `Member` of the logged-in user as principal. Every request needs a login. The module `app` has the main class with `@EnableScheduling`, the `Clock` and the implementation of `Mailer`. The module `rooms-tests` has the tests.
