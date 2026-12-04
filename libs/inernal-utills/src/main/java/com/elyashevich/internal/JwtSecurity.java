package com.elyashevich.internal;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.user.Role;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.configuration.JwtAutoConfiguration;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
@Import(JwtAutoConfiguration.class)
public class JwtSecurity {

    @Bean
    SecurityFilterChain jwtFilterChain(HttpSecurity http, JwtService jwtService) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(errors -> errors.authenticationEntryPoint(
                (request, response, error) -> unauthorized(response)))
            .authorizeHttpRequests(routes -> routes
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/properties/mine").hasRole("LANDLORD")
                .requestMatchers(HttpMethod.POST, "/api/properties", "/api/properties/**").hasRole("LANDLORD")
                .requestMatchers(HttpMethod.PUT, "/api/properties/**").hasRole("LANDLORD")
                .requestMatchers(HttpMethod.DELETE, "/api/properties/**").hasRole("LANDLORD")
                .requestMatchers(HttpMethod.GET, "/api/properties", "/api/properties/**",
                    "/actuator/health", "/actuator/health/**", "/actuator/prometheus").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(new AccessTokenFilter(jwtService), UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    private static void unauthorized(HttpServletResponse response) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
    }

    private static final class AccessTokenFilter extends OncePerRequestFilter {

        private final JwtService jwtService;

        private AccessTokenFilter(JwtService jwtService) {
            this.jwtService = jwtService;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                UUID principal;
                Role role;
                try {
                    principal = jwtService.extractUserId(authorization.substring(7));
                    role = jwtService.extractRole(authorization.substring(7));
                } catch (AppException exception) {
                    unauthorized(response);
                    return;
                }
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
                SecurityContextHolder.setContext(context);
            }
            chain.doFilter(request, response);
        }
    }
}
