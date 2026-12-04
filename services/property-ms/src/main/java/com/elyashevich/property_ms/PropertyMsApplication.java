package com.elyashevich.property_ms;

import com.elyashevich.internal.JwtSecurity;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@Import(JwtSecurity.class)
@SpringBootApplication
public class PropertyMsApplication {

    public static void main(String[] args) {
        SpringApplication.run(PropertyMsApplication.class, args);
    }
}
