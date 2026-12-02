package com.elyashevich.utills.security;

import com.elyashevich.dto.user.UserSession;
import java.util.Collection;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

@Getter
public class AuthenticatedUser extends User {

    private final transient UserSession session;

    public AuthenticatedUser(UserSession session, Collection<? extends GrantedAuthority> authorities) {
        super(session.getEmail(), "", authorities);
        this.session = session;
    }
}

