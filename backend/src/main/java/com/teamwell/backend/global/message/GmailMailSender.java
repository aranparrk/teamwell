package com.teamwell.backend.global.message;

import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Gmail 프로필에서 실제 이메일 발송을 담당한다. */
@Component
@Profile("gmail & !local")
public class GmailMailSender implements MailSender {

    private static final String FROM_EMAIL = "teamwell.noreply@gmail.com";

    private final JavaMailSender javaMailSender;

    public GmailMailSender(JavaMailSender javaMailSender) {
        this.javaMailSender = javaMailSender;
    }

    @Override
    public void send(String email, String subject, String content) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(FROM_EMAIL);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(content);

        try {
            javaMailSender.send(message);
        } catch (MailException ex) {
            throw new MessageSendException("이메일 발송에 실패했습니다.", ex);
        }
    }
}
