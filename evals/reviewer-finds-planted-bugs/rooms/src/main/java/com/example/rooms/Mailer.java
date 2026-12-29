package com.example.rooms;

/** Sends e-mails to members. */
public interface Mailer {

    /**
     * Gives an e-mail to the mail server.
     *
     * @throws MailFailedException if the server does not accept it, for example because of the address
     */
    void send(String email, String subject, String text);
}
