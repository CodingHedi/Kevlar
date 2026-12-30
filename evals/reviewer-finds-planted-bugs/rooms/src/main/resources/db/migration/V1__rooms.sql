CREATE TABLE member (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(200) NOT NULL UNIQUE,
    company_id    BIGINT,
    company_admin BOOLEAN      NOT NULL DEFAULT FALSE,
    CHECK (company_id IS NOT NULL OR NOT company_admin)
);

CREATE TABLE room (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(80)    NOT NULL UNIQUE,
    hourly_price NUMERIC(10, 2) NOT NULL CHECK (hourly_price >= 0)
);

CREATE TABLE booking (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id   BIGINT         NOT NULL REFERENCES room (id),
    member_id BIGINT         NOT NULL REFERENCES member (id),
    starts_at TIMESTAMP WITH TIME ZONE NOT NULL,
    ends_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    amount    NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    status    VARCHAR(20)    NOT NULL CHECK (status IN ('BOOKED', 'CANCELLED')),
    reminded  BOOLEAN        NOT NULL DEFAULT FALSE,
    CHECK (ends_at > starts_at)
);
CREATE INDEX booking_room ON booking (room_id, starts_at);
CREATE INDEX booking_member ON booking (member_id, starts_at);
CREATE INDEX booking_start ON booking (starts_at);
