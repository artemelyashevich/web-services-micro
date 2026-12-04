package com.elyashevich.communication_ms.configuration;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import com.elyashevich.utills.security.AbstractSecurityConfiguration;
import com.elyashevich.utills.security.AuthenticatedUser;
import com.elyashevich.utills.security.AuthenticationService;
import com.elyashevich.utills.session.UserSessionService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfigurations extends AbstractSecurityConfiguration {
    @Override
    protected RequestMatcher publicUrls() {
        return PathPatternRequestMatcher.withDefaults().matcher("/api/v1/auth/**");
    }

    @Bean
    public AuthenticationService authenticationService(JwtService jwtService, UserSessionService sessions) {
        return token -> {
            var id = jwtService.extractUserId(token, JwtType.ACCESS);
            var session = sessions.findActiveSession(id, token)
                .orElseThrow(() -> new AppException(AppExceptionCode.EX401));
            return new AuthenticatedUser(session, List.of(new SimpleGrantedAuthority("ROLE_" + session.getRole().name())));
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
