package com.teamwell.backend.auth;

import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.global.error.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring Security가 막은 요청을 공통 오류 형식({"error": {...}})으로 응답한다.
 *
 * <p>보안 필터는 컨트롤러보다 앞에서 돌아서 GlobalExceptionHandler가 받지 못한다. 그래서 여기서 같은 모양을 직접 만든다.
 * <ul>
 *   <li>로그인 안 함(토큰 없음·만료·위조) → 401 AUTH_REQUIRED</li>
 *   <li>로그인은 했지만 역할이 안 맞음 → 403 FORBIDDEN</li>
 * </ul>
 */
@Component
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public SecurityErrorHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        write(response, ErrorCode.AUTH_REQUIRED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        write(response, ErrorCode.FORBIDDEN);
    }

    private void write(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ErrorResponse.of(code, code.getDefaultMessage()));
    }
}
