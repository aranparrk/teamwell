package com.teamwell.backend.global.message;

public interface MailSender {

    /**
     * 메일을 보낸다.
     *
     * @param subject 제목. HTML이 아니라 일반 글자다
     * @param htmlContent HTML 본문. 사용자가 입력한 값은 부르는 쪽에서 이스케이프한다
     * @throws MessageSendException 메일을 보내지 못함
     */
    void send(String email, String subject, String htmlContent);
}
