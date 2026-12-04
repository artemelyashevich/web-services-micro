package com.elyashevich.internal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtServiceImpl;
import com.elyashevich.utills.auth.JwtType;
import com.elyashevich.utills.configuration.AuthProperties;
import jakarta.servlet.Filter;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringJUnitConfig(JwtSecurityTest.Config.class)
@WebAppConfiguration
class JwtSecurityTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JwtService jwtService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @Test
    void anonymousVisitorsCanReadTheCatalogButCannotReadOwnedListingsOrWrite() throws Exception {
        mvc.perform(get("/api/properties")).andExpect(status().isOk());
        mvc.perform(get("/api/properties/id")).andExpect(status().isOk());
        mvc.perform(get("/api/properties/mine")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/properties")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyLandlordsCanReadOwnedListingsCreateUpdateAndHide() throws Exception {
        for (Role role : Role.values()) {
            String token = jwtService.generateToken(UserSession.builder().id(UUID.randomUUID()).role(role).build(), JwtType.ACCESS);
            for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                get("/api/properties/mine"), post("/api/properties"), put("/api/properties/id"), delete("/api/properties/id")
            }) {
                mvc.perform(request.header("Authorization", "Bearer " + token))
                    .andExpect(role == Role.LANDLORD ? status().isOk() : status().isForbidden());
            }
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @Import(JwtSecurity.class)
    static class Config {
        @Bean
        JwtService jwtService() {
            String secret = "test-only-key-with-at-least-thirty-two-bytes";
            return new JwtServiceImpl(new AuthProperties(secret, secret, 3600));
        }

        @Bean
        Catalog catalog() {
            return new Catalog();
        }
    }

    @RestController
    static class Catalog {
        @GetMapping({"/api/properties", "/api/properties/id", "/api/properties/mine"})
        String read() {
            return "ok";
        }

        @RequestMapping(value = {"/api/properties", "/api/properties/id"},
            method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE})
        String write() {
            return "ok";
        }
    }
}
