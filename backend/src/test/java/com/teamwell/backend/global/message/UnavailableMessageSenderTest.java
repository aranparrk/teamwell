package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 프로필이 없을 때(배포 서버와 같은 조건) 문자·메일 발송이 성공한 척하지 않고 예외를 던지는지 확인한다.
 */
@SpringBootTest
class UnavailableMessageSenderTest {

    @Autowired
    private SmsSender smsSender;

    @Autowired
    private MailSender mailSender;

    @Test
    @DisplayName("UT-BE-COMMON-013 local이 아니면 문자를 보낼 때 MessageSendException이 난다")
    void smsThrows() {
        assertThatThrownBy(() -> smsSender.send("01000000000", "인증번호 123456"))
                .isInstanceOf(MessageSendException.class);
    }

    @Test
    @DisplayName("UT-BE-COMMON-014 local이 아니면 메일을 보낼 때 MessageSendException이 난다")
    void mailThrows() {
        assertThatThrownBy(() -> mailSender.send("hr@teamwell.test", "초대", "https://teamwell.test/invite"))
                .isInstanceOf(MessageSendException.class);
    }
}
