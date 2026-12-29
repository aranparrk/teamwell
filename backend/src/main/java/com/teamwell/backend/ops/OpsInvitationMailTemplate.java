package com.teamwell.backend.ops;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.web.util.HtmlUtils;

/**
 * 최초 인사 담당자에게 보낼 가입 초대 메일 문구.
 */
public final class OpsInvitationMailTemplate {

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter EXPIRATION_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private OpsInvitationMailTemplate() {}

    /** 메일 제목. HTML이 아니므로 이스케이프하지 않고, 헤더가 깨지지 않게 줄바꿈만 공백으로 바꾼다. */
    public static String subject(String companyName) {
        return "[TEAM·WELL] %s 인사 담당자 가입 안내".formatted(companyName.replaceAll("\\R", " "));
    }

    /** DB에 저장하는 UTC 만료 시각을 메일에 보여 줄 한국 시간 문구로 바꾼다. */
    public static String formatExpiresAt(LocalDateTime expiresAtUtc) {
        return expiresAtUtc.atOffset(ZoneOffset.UTC)
                .atZoneSameInstant(DISPLAY_ZONE)
                .format(EXPIRATION_FORMAT);
    }

    /**
     * HTML 본문을 만든다. 전달받은 값은 모두 여기서 이스케이프한다.
     * 메일 앱은 style 태그나 외부 CSS를 지우는 경우가 많아 태그마다 스타일을 직접 쓴다.
     */
    public static String content(
            String firstAdminName, String companyName, String invitationLink, String expiresAt) {
        return """
                <!DOCTYPE html>
                <html lang="ko">
                <body style="margin:0;padding:24px;font-family:sans-serif;font-size:16px;line-height:1.6;color:#1f2937;">
                <p>안녕하세요, %1$s님.</p>
                <p>%2$s의 인사 담당자로 TEAM·WELL에 초대되었습니다.<br>
                TEAM·WELL은 임직원 건강검진 일정과 사후관리를 돕는 서비스입니다.</p>
                <p>아래 버튼을 눌러 가입을 완료해 주세요.</p>
                <p style="margin:24px 0;"><a href="%3$s" style="display:inline-block;padding:12px 28px;\
                background-color:#4f2bd7;color:#ffffff;font-weight:bold;text-decoration:none;border-radius:8px;">가입하기</a></p>
                <p>버튼이 눌리지 않으면 아래 주소를 브라우저에 붙여 넣어 주세요.<br>
                <a href="%3$s" style="word-break:break-all;">%3$s</a></p>
                <p>이 링크는 %4$s까지 한 번만 사용할 수 있습니다.<br>
                만료되었다면 TEAM·WELL 담당자에게 재발송을 요청해 주세요.</p>
                <p style="font-size:14px;color:#6b7280;">본인이 받을 메일이 아니라면 이 메일을 무시해 주세요.<br>
                이 메일은 발신 전용입니다.</p>
                </body>
                </html>
                """.formatted(escape(firstAdminName), escape(companyName), escape(invitationLink), escape(expiresAt));
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
    }
}
