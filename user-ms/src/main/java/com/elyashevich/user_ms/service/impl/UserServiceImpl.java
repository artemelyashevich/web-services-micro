package com.elyashevich.user_ms.service.impl;

import com.elyashevich.user_ms.model.User;
import com.elyashevich.user_ms.repository.UserRepository;
import com.elyashevich.user_ms.service.UserService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    @Override
    public User save(User user) {
        return userRepository.save(user);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }
}
