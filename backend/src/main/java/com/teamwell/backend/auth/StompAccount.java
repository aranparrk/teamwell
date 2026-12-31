package com.teamwell.backend.auth;

import java.security.Principal;
import java.time.Instant;

/**
 * 실시간 연결(WebSocket)에 로그인한 사람. 서버는 이름(계정 ID)으로 받는 사람의 연결을 찾는다.
 *
 * @param accountId      계정 ID
 * @param tokenExpiresAt 연결할 때 쓴 Access Token의 만료 시각
 */
public record StompAccount(Long accountId, Instant tokenExpiresAt) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(accountId);
    }
}
