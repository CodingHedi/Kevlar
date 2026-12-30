package com.example.rooms;

/** The mail server did not accept an e-mail. */
public class MailFailedException extends RuntimeException {

    public MailFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
