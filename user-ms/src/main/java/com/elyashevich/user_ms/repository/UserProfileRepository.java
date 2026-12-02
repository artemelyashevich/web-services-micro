package com.elyashevich.user_ms.repository;

import com.elyashevich.user_ms.model.UserProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

}
