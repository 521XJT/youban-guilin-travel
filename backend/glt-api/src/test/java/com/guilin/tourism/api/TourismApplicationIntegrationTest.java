package com.guilin.tourism.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 基于内存 H2 与合成演示数据的接口冒烟测试，不连接外部数据库、地图或大模型服务。
 */
@SpringBootTest(properties = {"logging.level.com.guilin.tourism=warn"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class TourismApplicationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        registry.add("glt.security.jwt-secret", () -> Base64.getEncoder().encodeToString(bytes));
        registry.add("glt.admin-dir", () -> "target/test-admin");
    }

    private String loginAsDemoAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin_zhang\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.user.username").value("admin_zhang"))
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String token = body.path("data").path("token").asText();
        assertFalse(token.isBlank(), "JWT token must be issued for the demo administrator");
        return token;
    }

    @Test
    void anonymousVisitorCanReadDemoHomeData() throws Exception {
        mockMvc.perform(get("/api/v1/mini/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.banners").isArray());
    }

    @Test
    void demoAdminCanReadProfileDashboardAndDatabaseOverview() throws Exception {
        String token = loginAsDemoAdmin();
        String authorization = "Bearer " + token;

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("admin_zhang"));

        mockMvc.perform(get("/api/v1/dashboard/overview").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.statDate").exists());

        MvcResult tables = mockMvc.perform(get("/api/v1/jdbc/tables").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode tableData = objectMapper.readTree(tables.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertEquals(48, tableData.size(), "The synthetic H2 schema should contain 48 tables");
    }

    @Test
    void protectedDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/overview")).andExpect(status().isUnauthorized());
    }

    @Test
    void backendConfigAndSourceFilesAreNotPublishedAsStaticResources() throws Exception {
        mockMvc.perform(get("/pom.xml")).andExpect(status().isUnauthorized());

        String authorization = "Bearer " + loginAsDemoAdmin();
        for (String path : new String[]{"/pom.xml", "/application.yml", "/application-dev.yml", "/db/h2-schema.sql"}) {
            mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(404));
        }
    }
}
