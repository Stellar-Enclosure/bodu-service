package top.egon.cola.tianshi.bodu.adapter.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import top.egon.cola.tianshi.bodu.application.auth.BoduAuthApplicationService;
import top.egon.cola.tianshi.bodu.common.BoduApiResponse;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduI18n;
import top.egon.cola.tianshi.bodu.facade.auth.CustomerActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.ServiceActorVO;
import top.egon.cola.tianshi.bodu.facade.auth.StaffActorVO;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class BoduThreePlaneSecurityConfig {

    public static final String ROLE_CUSTOMER = "ROLE_BODU_CUSTOMER";
    public static final String ROLE_ADMIN = "ROLE_BODU_ADMIN";
    public static final String ROLE_INTERNAL = "ROLE_BODU_INTERNAL";

    @Bean
    public SecurityFilterChain boduSecurityFilterChain(
            HttpSecurity http,
            BoduAuthApplicationService authApplicationService,
            ObjectMapper objectMapper
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        .requestMatchers("/error", "/actuator/**").permitAll()
                        .requestMatchers("/api/v1/bodu/app/**").hasAuthority(ROLE_CUSTOMER)
                        .requestMatchers("/api/v1/bodu/admin/**").hasAuthority(ROLE_ADMIN)
                        .requestMatchers("/api/v1/bodu/internal/**").hasAuthority(ROLE_INTERNAL)
                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        new BoduPlaneBearerFilter(authApplicationService, objectMapper),
                        UsernamePasswordAuthenticationFilter.class
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, resp, authEx) -> writeError(
                                req,
                                resp,
                                objectMapper,
                                401,
                                "UNAUTHORIZED",
                                BoduI18n.choose(
                                        req.getHeader(HttpHeaders.ACCEPT_LANGUAGE),
                                        "未登录或认证令牌无效",
                                        "Authentication token missing or invalid"
                                )
                        ))
                        .accessDeniedHandler((req, resp, deniedEx) -> writeError(
                                req,
                                resp,
                                objectMapper,
                                403,
                                "FORBIDDEN",
                                BoduI18n.choose(
                                        req.getHeader(HttpHeaders.ACCEPT_LANGUAGE),
                                        "当前令牌无权访问该平面接口",
                                        "Current token is not permitted on this plane"
                                )
                        ))
                );
        return http.build();
    }

    static final class BoduPlaneBearerFilter extends OncePerRequestFilter {

        private final BoduAuthApplicationService authService;
        private final ObjectMapper objectMapper;

        BoduPlaneBearerFilter(BoduAuthApplicationService authService, ObjectMapper objectMapper) {
            this.authService = authService;
            this.objectMapper = objectMapper;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest req,
                HttpServletResponse resp,
                FilterChain chain
        ) throws ServletException, IOException {
            String path = resolvePath(req);
            String header = req.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                String token = header.substring(7).trim();
                try {
                    if (path.startsWith("/api/v1/bodu/app/")) {
                        CustomerActorVO actor = authService.verifyCustomerToken(token);
                        SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(
                                        actor, token, List.of(new SimpleGrantedAuthority(ROLE_CUSTOMER))
                                )
                        );
                    } else if (path.startsWith("/api/v1/bodu/admin/")) {
                        StaffActorVO actor = authService.verifyStaffToken(token);
                        SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(
                                        actor, token, List.of(new SimpleGrantedAuthority(ROLE_ADMIN))
                                )
                        );
                    } else if (path.startsWith("/api/v1/bodu/internal/")) {
                        ServiceActorVO actor = authService.verifyInternalServiceToken(token);
                        SecurityContextHolder.getContext().setAuthentication(
                                UsernamePasswordAuthenticationToken.authenticated(
                                        actor, token, List.of(new SimpleGrantedAuthority(ROLE_INTERNAL))
                                )
                        );
                    }
                } catch (BoduBizException ex) {
                    SecurityContextHolder.clearContext();
                    writeError(
                            req,
                            resp,
                            objectMapper,
                            401,
                            ex.getErrorCode(),
                            ex.localizedMessage(req.getHeader(HttpHeaders.ACCEPT_LANGUAGE))
                    );
                    return;
                }
            }
            chain.doFilter(req, resp);
        }

        private static String resolvePath(HttpServletRequest req) {
            String servletPath = req.getServletPath();
            if (servletPath != null && !servletPath.isBlank()) {
                return servletPath;
            }
            String uri = req.getRequestURI();
            return uri != null ? uri : "";
        }
    }

    private static void writeError(
            HttpServletRequest req,
            HttpServletResponse resp,
            ObjectMapper mapper,
            int status,
            String errorCode,
            String message
    ) throws IOException {
        resp.setStatus(status);
        resp.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        BoduApiResponse<Void> body = BoduApiResponse.fail(status, errorCode, message);
        resp.getWriter().write(mapper.writeValueAsString(body));
    }
}
