package com.ecommerce.backend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Hesap uçlarını gerçek güvenlik zinciriyle çağıran testlerin ortak yardımcıları. */
abstract class AuthApiTestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    protected record Response(int status, JsonNode body) {
        String errorCode() {
            return body.at("/errorCode").asText();
        }

        String token() {
            return body.at("/data/token").asText();
        }

        String role() {
            return body.at("/data/role").asText();
        }
    }

    protected Response postJson(String path, Map<String, ?> body) throws Exception {
        return send(post(path), body);
    }

    protected Response postJson(String path, String token, Map<String, ?> body) throws Exception {
        return send(post(path).header("Authorization", "Bearer " + token), body);
    }

    protected Response login(String email, String password) throws Exception {
        return postJson("/api/auth/login", Map.of("email", email, "password", password));
    }

    protected Response register(String email, String password) throws Exception {
        Response response = postJson("/api/auth/register",
                Map.of("email", email, "password", password, "firstName", "Ad", "lastName", "Soyad"));
        assertThat(response.status()).isEqualTo(201);
        return response;
    }

    protected int adminOrdersStatus(String token) throws Exception {
        return getStatus("/api/order/admin", token);
    }

    protected int ordersStatus(String token) throws Exception {
        return getStatus("/api/order", token);
    }

    private int getStatus(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token)).andReturn().getResponse()
                .getStatus();
    }

    private Response send(MockHttpServletRequestBuilder request, Map<String, ?> body) throws Exception {
        var response = mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))).andReturn().getResponse();
        return new Response(response.getStatus(), objectMapper.readTree(response.getContentAsByteArray()));
    }
}
