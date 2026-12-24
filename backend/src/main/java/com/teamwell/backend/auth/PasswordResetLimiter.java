package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 비밀번호 재설정의 요청·재발송·인증번호 입력 횟수를 센다.
 * <p>
 * 있는 계정과 없는 계정, 진짜 증표와 가짜 증표를 똑같이 센다. 한쪽만 막으면 429로 가입 여부가 드러난다.
 */
@Component
public class PasswordResetLimiter {

    private final int maxCodeFailures;
    private final RequestCounter emailCounter;
    private final RequestCounter requestIpCounter;
    private final RequestCounter sendIntervalCounter;
    private final RequestCounter sendCounter;
    private final RequestCounter resendIpCounter;
    private final RequestCounter codeCounter;
    private final RequestCounter codeIpCounter;

    @Autowired
    public PasswordResetLimiter(
            @Value("${teamwell.auth.password-reset-max-requests}") int maxRequests,
            @Value("${teamwell.auth.password-reset-max-requests-per-ip}") int maxRequestsPerIp,
            @Value("${teamwell.auth.password-reset-request-window}") Duration window,
            @Value("${teamwell.auth.sms-resend-interval}") Duration resendInterval,
            @Value("${teamwell.auth.sms-max-sends}") int maxSends,
            @Value("${teamwell.auth.sms-send-window}") Duration sendWindow,
            @Value("${teamwell.auth.sms-max-failures}") int maxCodeFailures
    ) {
        this(maxRequests, maxRequestsPerIp, window, resendInterval, maxSends, sendWindow, maxCodeFailures,
                Clock.systemUTC());
    }

    /** 테스트에서 시간을 바꿔 끼울 때 쓴다. */
    PasswordResetLimiter(int maxRequests, int maxRequestsPerIp, Duration window, Duration resendInterval,
            int maxSends, Duration sendWindow, int maxCodeFailures, Clock clock) {
        this.maxCodeFailures = maxCodeFailures;
        this.emailCounter = new RequestCounter(maxRequests, window, clock);
        this.requestIpCounter = new RequestCounter(maxRequestsPerIp, window, clock);
        // 한 번 보내면 재발송 간격이 지날 때까지 다음 한 번을 막는다.
        this.sendIntervalCounter = new RequestCounter(1, resendInterval, clock);
        this.sendCounter = new RequestCounter(maxSends, sendWindow, clock);
        this.resendIpCounter = new RequestCounter(maxRequestsPerIp, window, clock);
        this.codeCounter = new RequestCounter(maxCodeFailures, window, clock);
        this.codeIpCounter = new RequestCounter(maxRequestsPerIp, window, clock);
    }

    /**
     * 재설정 요청을 계정을 찾기 전에 한 번으로 센다.
     *
     * @throws com.teamwell.backend.global.error.BusinessException 429 RATE_LIMITED: 허용 횟수를 넘김
     */
    public void startRequest(String email, String ip) {
        requestIpCounter.add(ip);
        emailCounter.add(email);
    }

    /** 새로 준 증표의 첫 발송을 센다. 가짜 증표도 똑같이 세야 재발송 때 같은 답을 준다. */
    public void recordFirstSend(byte[] tokenHash) {
        String key = toKey(tokenHash);
        sendIntervalCounter.add(key);
        sendCounter.add(key);
    }

    /**
     * 재발송 요청을 증표를 찾기 전에 한 번으로 센다.
     *
     * @throws com.teamwell.backend.global.error.BusinessException 429 RATE_LIMITED: 재발송 간격 전, 허용 횟수를 넘김
     */
    public void startResend(byte[] tokenHash, String ip) {
        String key = toKey(tokenHash);
        resendIpCounter.add(ip);
        sendIntervalCounter.add(key);
        sendCounter.add(key);
    }

    /**
     * 인증번호 입력을 확인하기 전에 한 번으로 센다.
     *
     * @return 이번 입력이 허용된 마지막 입력이면 true. 이번에도 틀리면 429를 준다.
     * @throws com.teamwell.backend.global.error.BusinessException 429 RATE_LIMITED: 허용 횟수를 넘김
     */
    public boolean startCodeCheck(byte[] tokenHash, String ip) {
        codeIpCounter.add(ip);
        return codeCounter.add(toKey(tokenHash)) >= maxCodeFailures;
    }

    private static String toKey(byte[] tokenHash) {
        return HexFormat.of().formatHex(tokenHash);
    }
}
