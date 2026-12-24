package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** 실제 메일을 보내지 않고 발송 요청과 오류 전달을 확인한다. */
class GmailMailSenderTest {

    private final JavaMailSender javaMailSender = mock(JavaMailSender.class);
    private final GmailMailSender sender = new GmailMailSender(javaMailSender);

    @Test
    @DisplayName("UT-BE-OPS-042 발신 주소와 수신자, 제목, 본문을 메일 발송기에 전달한다")
    void sendsMessage() {
        sender.send("recipient@example.com", "제목", "본문");

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getFrom()).isEqualTo("teamwell.noreply@gmail.com");
        assertThat(message.getTo()).containsExactly("recipient@example.com");
        assertThat(message.getSubject()).isEqualTo("제목");
        assertThat(message.getText()).isEqualTo("본문");
    }

    @Test
    @DisplayName("UT-BE-OPS-043 메일 발송 실패를 메시지 발송 예외로 전달한다")
    void propagatesSendFailure() {
        MailSendException failure = new MailSendException("발송 실패");
        doThrow(failure).when(javaMailSender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send("recipient@example.com", "제목", "본문"))
                .isInstanceOf(MessageSendException.class)
                .hasCause(failure);
    }
}
