package com.teamwell.backend.ops;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

/**
 * 초대 메일 재발송 제한(API-OPS-006 재발송 정책).
 * 발송에 성공한 시각 목록만으로 계산하므로 횟수·차단 시각 컬럼이 필요 없다.
 */
final class InvitationResendPolicy {

    static final Duration COOLDOWN = Duration.ofMinutes(3);
    static final Duration BLOCK = Duration.ofHours(24);
    static final int MAX_RESENDS = 5;

    private InvitationResendPolicy() {
    }

    /**
     * @param sentTimes 발송에 성공한 시각(오래된 순). 첫 번째는 최초 발송이라 횟수에서 뺀다.
     * @throws BusinessException 429 RATE_LIMITED: 3분 대기 중이거나 24시간 차단 중
     */
    static void check(List<LocalDateTime> sentTimes, LocalDateTime now) {
        if (sentTimes.isEmpty()) {
            return;
        }

        int resendCount = 0;
        LocalDateTime blockedFrom = null;
        for (LocalDateTime sentAt : sentTimes.subList(1, sentTimes.size())) {
            // 5회를 다 쓴 뒤에 나간 발송은 차단이 풀린 것이므로 새로 센다.
            if (resendCount == MAX_RESENDS) {
                resendCount = 0;
            }
            resendCount++;
            if (resendCount == MAX_RESENDS) {
                blockedFrom = sentAt;
            }
        }

        if (resendCount == MAX_RESENDS && now.isBefore(blockedFrom.plus(BLOCK))) {
            throw new BusinessException(ErrorCode.RATE_LIMITED,
                    "재발송 횟수를 모두 사용했습니다. 24시간 후에 다시 시도해 주세요.");
        }
        if (now.isBefore(sentTimes.getLast().plus(COOLDOWN))) {
            throw new BusinessException(ErrorCode.RATE_LIMITED,
                    "마지막 발송 후 3분이 지나야 다시 보낼 수 있습니다.");
        }
    }
}
