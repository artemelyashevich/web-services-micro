package com.elyashevich.user_ms;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5440/identity",
    "spring.datasource.username=identity_ms",
    "spring.datasource.password=identity_ms_pass"
})
class UserMsApplicationTests {

	@Test
	void contextLoads() {
	}

}
