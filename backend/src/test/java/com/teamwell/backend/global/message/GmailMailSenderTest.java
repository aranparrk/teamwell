package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

/** 실제 메일을 보내지 않고 발송 요청과 오류 전달을 확인한다. */
class GmailMailSenderTest {

    private final JavaMailSender javaMailSender = mock(JavaMailSender.class);
    private final GmailMailSender sender = new GmailMailSender(javaMailSender);

    @Test
    @DisplayName("UT-BE-OPS-042 발신 주소와 수신자, 제목, HTML 본문을 메일 발송기에 전달한다")
    void sendsMessage() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(javaMailSender.createMimeMessage()).thenReturn(message);

        sender.send("recipient@example.com", "제목", "<p>본문</p>");

        verify(javaMailSender).send(message);
        message.saveChanges();  // 실제 발송 때처럼 본문 형식을 메일 헤더에 반영한다.
        assertThat(message.getFrom()).containsExactly(new InternetAddress("teamwell.noreply@gmail.com"));
        assertThat(((InternetAddress) message.getFrom()[0]).getPersonal()).isEqualTo("TEAM·WELL");
        assertThat(message.getAllRecipients()).containsExactly(new InternetAddress("recipient@example.com"));
        assertThat(message.getSubject()).isEqualTo("제목");
        assertThat(message.getContentType()).startsWith("text/html");
        assertThat(message.getContent()).isEqualTo("<p>본문</p>");
    }

    @Test
    @DisplayName("UT-BE-OPS-043 메일 발송 실패를 메시지 발송 예외로 전달한다")
    void propagatesSendFailure() {
        MailSendException failure = new MailSendException("발송 실패");
        when(javaMailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        doThrow(failure).when(javaMailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> sender.send("recipient@example.com", "제목", "본문"))
                .isInstanceOf(MessageSendException.class)
                .hasCause(failure);
    }
}
