package com.teamwell.backend.global.message;

public interface MailSender {

    void send(String email, String subject, String content);
}
