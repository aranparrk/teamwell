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
     * 메일 앱은 style 태그나 외부 CSS, body 스타일, 문단 기본 간격을 지우는 경우가 있어
     * 글꼴은 바깥 div에, 글자 크기와 간격은 태그마다 직접 쓴다.
     */
    public static String content(
            String firstAdminName, String companyName, String invitationLink, String expiresAt) {
        return """
                <!DOCTYPE html>
                <html lang="ko">
                <body style="margin:0;padding:0;">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0">
                <tr><td align="center" style="padding:32px 16px;">
                <div style="max-width:520px;margin:0 auto;padding:36px 32px;box-sizing:border-box;text-align:left;\
                border:1px solid #d1d5db;border-radius:12px;background-color:#ffffff;\
                font-family:'Apple SD Gothic Neo','Malgun Gothic',sans-serif;color:#1f2937;word-break:keep-all;">
                <p style="margin:0 0 24px;font-size:15px;line-height:1.5;font-weight:bold;color:#4f2bd7;">TEAM·WELL</p>
                <h1 style="margin:0 0 24px;font-size:22px;line-height:1.4;font-weight:bold;color:#111827;">인사 담당자 가입 안내</h1>
                <p style="margin:0 0 16px;font-size:16px;line-height:1.6;">안녕하세요, %1$s님.</p>
                <p style="margin:0 0 28px;font-size:16px;line-height:1.6;"><strong>%2$s</strong>의 인사 담당자로 초대되었습니다.<br>
                아래 버튼을 눌러 가입을 완료해 주세요.</p>
                <a href="%3$s" style="display:block;margin:0 0 28px;padding:16px 0;border:2px solid #4f2bd7;\
                border-radius:8px;background-color:#ffffff;color:#4f2bd7;font-size:18px;line-height:1.5;\
                font-weight:bold;text-align:center;text-decoration:none;">가입하기</a>
                <div style="margin:0 0 28px;padding:16px;background-color:#f3f0ff;border-radius:8px;">
                <p style="margin:0 0 4px;font-size:15px;line-height:1.6;"><strong>%4$s까지</strong> 한 번만 사용할 수 있습니다.</p>
                <p style="margin:0;font-size:14px;line-height:1.6;color:#4b5563;">만료되었다면 TEAM·WELL 담당자에게 재발송을 요청해 주세요.</p>
                </div>
                <div style="padding:20px 0 0;border-top:1px solid #e5e7eb;">
                <p style="margin:0;font-size:13px;line-height:1.6;color:#6b7280;">버튼이 눌리지 않으면 아래 주소를 브라우저에 붙여 넣어 주세요.</p>
                <p style="margin:0 0 16px;font-size:13px;line-height:1.6;"><a href="%3$s" style="color:#6b7280;word-break:break-all;">%3$s</a></p>
                <p style="margin:0;font-size:13px;line-height:1.6;color:#6b7280;">본인이 받을 메일이 아니라면 무시해 주세요. 발신 전용 메일입니다.</p>
                </div>
                </div>
                </td></tr>
                </table>
                </body>
                </html>
                """.formatted(escape(firstAdminName), escape(companyName), escape(invitationLink), escape(expiresAt));
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
    }
}
