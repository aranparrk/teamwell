package com.teamwell.backend.auth;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 지금 유효한 가입 약관 목록. 약관 본문은 resources/terms 폴더의 파일에 둔다.
 * <p>
 * 본문을 바꾸면 버전도 올린다. 동의 기록에는 버전만 남으므로, 버전이 그대로면 어떤 글에 동의했는지 알 수 없다.
 * 약관 파일이 없으면 서버가 켜지지 않는다. 동의 없이 가입되는 것보다 배포할 때 바로 알아차리는 편이 낫다.
 */
@Component
public class TermCatalog {

    // TODO(#57): 약관 항목과 문구가 확정되면 본문 파일과 버전을 바꾼다. 지금은 임시 문구다.
    private static final String DRAFT_VERSION = "v0.1";

    private final List<Term> terms = List.of(
            required("SERVICE_TERMS", "서비스 이용약관", "service-terms.txt"),
            required("PRIVACY_COLLECTION", "개인정보 수집·이용 동의", "privacy-collection.txt"),
            // 건강정보는 민감정보라 다른 개인정보 동의와 나눠서 받는다(개인정보 보호법 제23조).
            required("HEALTH_INFO_PROCESSING", "건강정보(민감정보) 처리 동의", "health-info-processing.txt"));

    public List<Term> getTerms() {
        return terms;
    }

    private static Term required(String code, String title, String fileName) {
        try {
            String content = new ClassPathResource("terms/" + fileName).getContentAsString(StandardCharsets.UTF_8);
            return new Term(code, DRAFT_VERSION, title, content.strip(), true);
        } catch (IOException e) {
            throw new UncheckedIOException("약관 파일을 읽지 못했습니다: " + fileName, e);
        }
    }

    /** 약관 한 건. API 응답 DTO가 아니다. */
    public record Term(String code, String version, String title, String content, boolean required) {
    }
}
