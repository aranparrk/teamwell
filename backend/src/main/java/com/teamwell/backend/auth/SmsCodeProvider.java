package com.teamwell.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 문자 인증번호를 만들고, DB에 저장할 값(HMAC)으로 바꾼다.
 * 원문은 문자로만 보내고 DB와 로그에는 남기지 않는다.
 */
@Component
public class SmsCodeProvider {

    private static final int CODE_BOUND = 1_000_000;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String KEY_PURPOSE = "teamwell-sms-code:";

    private final SecureRandom secureRandom = new SecureRandom();
    private final SecretKey key;

    public SmsCodeProvider(@Value("${teamwell.jwt.secret}") String secret) {
        // 새 비밀값을 늘리지 않으려고 JWT_SECRET 앞에 용도를 붙여 인증번호 전용 키로 쓴다.
        this.key = new SecretKeySpec((KEY_PURPOSE + secret).getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
    }

    /** 문자로 보낼 인증번호 6자리를 만든다. */
    public String createCode() {
        int number = secureRandom.nextInt(CODE_BOUND);  // ← 0 ~ 999999 중 예측할 수 없는 숫자 하나
        return String.format("%06d", number);           // ← 42가 나와도 "000042"로 앞을 0으로 채운다
    }

    /** 인증번호를 HMAC(32바이트)으로 바꾼다. 저장할 때와 맞는지 비교할 때 둘 다 이걸 쓴다. */
    public byte[] hash(String phoneNumber, String code) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);  // ← HMAC 도구를 꺼낸다
            mac.init(key);                              // ← 우리 서버만 아는 비밀키를 넣는다
            String target = phoneNumber + ":" + code;   // ← 번호를 섞어서, 같은 인증번호라도 사람마다 결과가 다르다
            return mac.doFinal(target.getBytes(StandardCharsets.UTF_8));  // ← 결과는 항상 32바이트
        } catch (GeneralSecurityException e) {
            // HmacSHA256은 모든 자바에 들어 있어서 여기 오면 실행 환경이 깨진 것이다. 숨기지 않고 서버 오류로 올린다(COM-07).
            throw new IllegalStateException("인증번호를 변환할 수 없습니다.", e);
        }
    }
}
