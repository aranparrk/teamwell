package com.teamwell.backend.ops;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** TW-12AB-34CD 형식의 기업코드를 무작위로 만든다. 중복 확인은 저장할 때 DB가 한다. */
@Component
public class CompanyCodeGenerator {

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        return "TW-" + block() + "-" + block();
    }

    // 숫자 2자리 + 영문 대문자 2자리
    private String block() {
        return "" + digit() + digit() + letter() + letter();
    }

    private char digit() {
        return (char) ('0' + random.nextInt(10));
    }

    private char letter() {
        return (char) ('A' + random.nextInt(26));
    }
}
