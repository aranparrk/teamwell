package com.teamwell.backend.global.message;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Gmail 프로필에서 실제 이메일 발송을 담당한다. */
@Component
@Profile("gmail & !local")
public class GmailMailSender implements MailSender {

    private static final String FROM_EMAIL = "teamwell.noreply@gmail.com";
    private static final String FROM_NAME = "TEAM·WELL";

    private final JavaMailSender javaMailSender;

    public GmailMailSender(JavaMailSender javaMailSender) {
        this.javaMailSender = javaMailSender;
    }

    @Override
    public void send(String email, String subject, String htmlContent) {
        try {
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(FROM_EMAIL, FROM_NAME);
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);  // true면 본문을 HTML로 보낸다.

            javaMailSender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            throw new MessageSendException("이메일 발송에 실패했습니다.", ex);
        }
    }
}
