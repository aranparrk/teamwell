package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 최초 인사 담당자에게 보낼 가입 초대 메일 문구.
 */
public final class OpsInvitationMailTemplate {

    public static final String SUBJECT = "[TeamWell] 최초 인사 담당자 가입 초대";

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter EXPIRATION_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm '(한국 시간)'");

    private OpsInvitationMailTemplate() {}

    /** DB에 저장하는 UTC 만료 시각을 메일에 보여 줄 한국 시간 문구로 바꾼다. */
    public static String formatExpiresAt(LocalDateTime expiresAtUtc) {
        return expiresAtUtc.atOffset(ZoneOffset.UTC)
                .atZoneSameInstant(DISPLAY_ZONE)
                .format(EXPIRATION_FORMAT);
    }

    // 담당자명, 기업명, 전달받은 초대 링크와 표시용 만료 시각을 본문에 넣는다.
    public static String content(
            String firstAdminName, String companyName, String invitationLink, String expiresAt) {
        return """
                안녕하세요, %s님.

                %s의 TeamWell 최초 인사 담당자로 초대되었습니다.

                아래 링크를 통해 회원가입을 진행해 주세요.

                %s

                초대 링크는 한 번만 사용할 수 있으며, 발급 후 30분이 지나면 사용할 수 없습니다.
                만료 시각은 %s입니다.

                링크가 만료되었거나 가입 중 문제가 발생하면 TeamWell 서비스 운영자에게 문의해 주세요.

                감사합니다.
                TeamWell 운영팀
                """.formatted(firstAdminName, companyName, invitationLink, expiresAt);
    }
}
