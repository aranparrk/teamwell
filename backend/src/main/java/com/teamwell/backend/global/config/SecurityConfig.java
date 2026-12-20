package com.teamwell.backend.global.config;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.JwtAuthenticationFilter;
import com.teamwell.backend.auth.JwtTokenProvider;
import com.teamwell.backend.auth.SecurityErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정은 이 파일 한 곳에만 둔다(BE-22).
 */
@Configuration
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;
    private final SecurityErrorHandler securityErrorHandler;

    public SecurityConfig(JwtTokenProvider jwtTokenProvider, SecurityErrorHandler securityErrorHandler) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.securityErrorHandler = securityErrorHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())          // JWT를 헤더로 보내므로 쿠키 기반 CSRF 방어가 필요 없다.
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())     // 로그인은 JSON API로 한다. 기본 로그인 화면을 끈다.
                .httpBasic(basic -> basic.disable())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(securityErrorHandler)   // 로그인 안 함 → 401
                        .accessDeniedHandler(securityErrorHandler))       // 역할 안 맞음 → 403
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()  // 로그인 없이 열 주소
                        .requestMatchers("/api/v1/ops/**").hasRole(AccountRole.OPERATOR.name())  // 운영자 전용
                        .anyRequest().authenticated())    // 나머지는 전부 로그인 필요
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
