package com.teamwell.backend.global.message;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;

/**
 * local 프로필에서 문자·메일을 실제로 보내지 않고 내용을 로그에 출력하는지 확인한다.
 */
@SpringBootTest
@ActiveProfiles("local")
@ExtendWith(OutputCaptureExtension.class)
class LocalMessageSenderTest {

    @Autowired
    private SmsSender smsSender;

    @Autowired
    private MailSender mailSender;

    @Test
    @DisplayName("UT-BE-COMMON-011 local이면 문자를 보내지 않고 받는 번호와 내용을 로그에 출력한다")
    void smsIsLogged(CapturedOutput output) {
        smsSender.send("01000000000", "인증번호 123456");

        assertThat(output.getOut()).contains("01000000000", "인증번호 123456");
    }

    @Test
    @DisplayName("UT-BE-COMMON-012 local이면 메일을 보내지 않고 받는 주소·제목·내용을 로그에 출력한다")
    void mailIsLogged(CapturedOutput output) {
        mailSender.send("hr@teamwell.test", "TeamWell 초대", "https://teamwell.test/invite");

        assertThat(output.getOut())
                .contains("hr@teamwell.test", "TeamWell 초대", "https://teamwell.test/invite");
    }
}
