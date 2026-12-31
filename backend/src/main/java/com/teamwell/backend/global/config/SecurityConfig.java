package com.teamwell.backend.global.config;

import java.util.Map;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.JwtAuthenticationFilter;
import com.teamwell.backend.auth.JwtTokenProvider;
import com.teamwell.backend.auth.SecurityErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정은 이 파일 한 곳에만 둔다(BE-22).
 */
@Configuration
public class SecurityConfig {

    /** 저장하는 해시 앞에 붙는 이름. "{argon2}$argon2id$..." 모양으로 저장된다. */
    private static final String PASSWORD_ENCODER_ID = "argon2";

    // Argon2id 설정값. OWASP Password Storage Cheat Sheet의 최소 권장값(메모리 19 MiB, 반복 2회, 병렬 1)이다.
    private static final int ARGON2_SALT_LENGTH = 16;
    private static final int ARGON2_HASH_LENGTH = 32;
    private static final int ARGON2_PARALLELISM = 1;
    private static final int ARGON2_MEMORY_KIB = 19456;
    private static final int ARGON2_ITERATIONS = 2;

    /** 개발용 토큰 주소. local 프로필에서만 로그인 없이 연다. */
    private static final String DEV_PATH = "/api/v1/dev/**";

    private final JwtTokenProvider jwtTokenProvider;
    private final SecurityErrorHandler securityErrorHandler;
    private final Environment environment;

    public SecurityConfig(JwtTokenProvider jwtTokenProvider, SecurityErrorHandler securityErrorHandler,
            Environment environment) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.securityErrorHandler = securityErrorHandler;
        this.environment = environment;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        boolean local = environment.matchesProfiles("local");
        http
                .csrf(csrf -> csrf.disable())          // JWT를 헤더로 보내므로 쿠키 기반 CSRF 방어가 필요 없다.
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())     // 로그인은 JSON API로 한다. 기본 로그인 화면을 끈다.
                .httpBasic(basic -> basic.disable())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(securityErrorHandler)   // 로그인 안 함 → 401
                        .accessDeniedHandler(securityErrorHandler))       // 역할 안 맞음 → 403
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll();  // 로그인 없이 열 주소
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll();  // 로그인은 토큰이 없을 때 부른다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/token/refresh").permitAll();  // Access Token이 만료된 뒤 쿠키로 부른다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").permitAll();  // Access Token이 만료돼도 쿠키로 로그아웃할 수 있게 연다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/affiliations/verify").permitAll();  // 가입 전이라 토큰이 없다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/invitations/verify").permitAll();  // 초대 메일 링크로 들어와 토큰이 없다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/sms-verifications",
                            "/api/v1/auth/sms-verifications/confirm").permitAll();  // 가입 전이라 소속 확인 증표로 확인한다
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/auth/terms").permitAll();  // 가입 전에 약관을 읽는다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/registrations").permitAll();  // 가입 전이라 가입 증표로 확인한다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/reaffiliations/identity",
                            "/api/v1/auth/reaffiliations").permitAll();  // 소속이 없어 로그인할 수 없는 계정이 증표로 확인받는다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/password-resets",
                            "/api/v1/auth/password-resets/resend",
                            "/api/v1/auth/password-resets/complete").permitAll();  // 비밀번호를 잊어 로그인할 수 없을 때 부른다
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/google/authorizations",
                            "/api/v1/auth/google/exchange",
                            "/api/v1/auth/registrations/google").permitAll();  // Google 로그인·가입. 계정 연결은 서비스에서 로그인을 확인한다
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/auth/google/callback").permitAll();  // Google이 브라우저를 돌려보내는 주소
                    // 브라우저는 WebSocket 연결 요청에 토큰을 붙일 수 없다. 토큰은 연결 뒤 첫 메시지에서 StompAuthInterceptor가 확인한다.
                    auth.requestMatchers(HttpMethod.GET, WebSocketConfig.ENDPOINT).permitAll();
                    if (local) {
                        // local이 아니면 이 줄이 없으므로 개발용 주소도 "로그인 필요"로 남는다.
                        auth.requestMatchers(DEV_PATH).permitAll();
                    }
                    auth.requestMatchers("/api/v1/ops/**").hasRole(AccountRole.OPERATOR.name());  // 운영자 전용
                    auth.requestMatchers("/api/v1/exam-submissions/**").hasRole(AccountRole.HEALTH_MANAGER.name());  // 보건 담당자 전용(검진 결과)
                    auth.requestMatchers("/api/v1/dashboards/health", "/api/v1/follow-up-candidates/**",
                            "/api/v1/follow-up-cases/**", "/api/v1/follow-up-drafts/**",
                            "/api/v1/follow-up-consultations/**")
                            .hasRole(AccountRole.HEALTH_MANAGER.name());  // 보건 담당자 전용(대시보드·사후관리·안내 초안)
                    auth.requestMatchers("/api/v1/exam-notifications/**")
                            .hasRole(AccountRole.COMPANY_ADMIN.name());  // 기업 인사 담당자 전용(검진 독려·이력)
                    // 안내 발송 이력 조회와 발송 실패 알림 다시 보내기. 공통 알림 API(/api/v1/notifications, /{id})는 여기에 넣지 않는다.
                    auth.requestMatchers("/api/v1/follow-up-guidances/**", "/api/v1/notifications/*/deliveries")
                            .hasRole(AccountRole.HEALTH_MANAGER.name());  // 보건 담당자 전용(안내 발송 이력·다시 보내기)
                    // 추가검진 재안내만 연다. /api/v1/exam-assignments의 다른 주소는 인사 담당자 것이라 넓게 잡지 않는다.
                    auth.requestMatchers("/api/v1/exam-assignments/*/reminders")
                            .hasRole(AccountRole.HEALTH_MANAGER.name());  // 보건 담당자 전용(추가검진 재안내)
                    auth.anyRequest().authenticated();    // 나머지는 전부 로그인 필요
                })
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 비밀번호 해시 도구. 새 비밀번호는 Argon2id로 저장한다.
     * <p>
     * DelegatingPasswordEncoder로 감싸서 해시 앞에 "{argon2}"를 붙인다.
     * 나중에 설정값이나 방식을 바꿔도 이미 저장된 해시를 앞 이름으로 구분해 계속 검사할 수 있다.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        Argon2PasswordEncoder argon2 = new Argon2PasswordEncoder(
                ARGON2_SALT_LENGTH, ARGON2_HASH_LENGTH, ARGON2_PARALLELISM, ARGON2_MEMORY_KIB, ARGON2_ITERATIONS);
        return new DelegatingPasswordEncoder(PASSWORD_ENCODER_ID, Map.of(PASSWORD_ENCODER_ID, argon2));
    }
}
