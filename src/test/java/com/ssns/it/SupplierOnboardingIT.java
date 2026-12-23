package com.ssns.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ssns.common.Hashing;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Review comments: API-key authentication + supplier onboarding, end to end. */
class SupplierOnboardingIT extends AbstractPostgresIT {

    private static final String ADMIN_URL = "/api/v1/admin/suppliers";

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void adminApiRequiresAdminKeyBeforeValidatingTheBody() throws Exception {
        mockMvc.perform(get(ADMIN_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_UNAUTHORIZED"));
        mockMvc.perform(get(ADMIN_URL).header(ADMIN_KEY_HEADER, "wrong"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ADMIN_UNAUTHORIZED"));
        // invalid body + no key: still 401, so anonymous callers learn nothing about validation
        mockMvc.perform(post(ADMIN_URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        // a supplier key is not an admin key
        mockMvc.perform(get(ADMIN_URL).header(ADMIN_KEY_HEADER, apiKey("SUP-001")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createSupplierValidatesInput() throws Exception {
        admin(post(ADMIN_URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"supplierCode\":\"bad code\",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"))
                .andExpect(jsonPath("$.errors.length()").value(2));
        admin(post(ADMIN_URL).contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        admin(post(ADMIN_URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"supplierCode\":\"SUP-001\",\"name\":\"Clash\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUPPLIER_ALREADY_EXISTS"));
        admin(get(ADMIN_URL + "/SUP-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUPPLIER_NOT_FOUND"));
    }

    @Test
    void onboardIssueUseDeactivateAndRevoke() throws Exception {
        // 1. onboard
        admin(post(ADMIN_URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"supplierCode\":\"SUP-ONB1\",\"name\":\"Northwind Traders\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supplierCode").value("SUP-ONB1"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").exists());

        // 2. issue a key (no body = never expires)
        JsonNode issued = json(admin(post(ADMIN_URL + "/SUP-ONB1/api-keys"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String key = issued.path("apiKey").asText();
        long keyId = issued.path("id").asLong();
        assertThat(key).startsWith("ssns_").hasSize(48);
        assertThat(issued.path("keyPrefix").asText()).isEqualTo(key.substring(0, 12));

        // only the hash is stored
        assertThat(jdbc.queryForObject("SELECT key_sha256 FROM supplier_api_key WHERE id = ?", String.class, keyId))
                .isEqualTo(Hashing.sha256Hex(key.getBytes(StandardCharsets.UTF_8)));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM supplier_api_key WHERE key_sha256 = ? OR key_prefix = ?",
                Integer.class, key, key)).isZero();

        // 3. the key authenticates: an unknown file is a 404, not a 401
        String someFile = BASE_URL + "/" + UUID.randomUUID();
        mockMvc.perform(get(someFile).header(API_KEY_HEADER, key))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
        assertThat(jdbc.queryForObject("SELECT last_used_at IS NOT NULL FROM supplier_api_key WHERE id = ?",
                Boolean.class, keyId)).isTrue();

        // 4. deactivate -> 403, reactivate -> works again
        admin(patch(ADMIN_URL + "/SUP-ONB1").contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get(someFile).header(API_KEY_HEADER, key))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPPLIER_INACTIVE"));
        admin(patch(ADMIN_URL + "/SUP-ONB1").contentType(MediaType.APPLICATION_JSON).content("{\"active\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(get(someFile).header(API_KEY_HEADER, key)).andExpect(status().isNotFound());

        // 5. expiry must be in the future
        admin(post(ADMIN_URL + "/SUP-ONB1/api-keys").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expiresAt\":\"2020-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("expiresAt"));

        // 6. revoke -> 401 immediately; revoking twice is idempotent
        admin(delete(ADMIN_URL + "/SUP-ONB1/api-keys/" + keyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.revokedAt").exists());
        mockMvc.perform(get(someFile).header(API_KEY_HEADER, key))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
        admin(delete(ADMIN_URL + "/SUP-ONB1/api-keys/" + keyId)).andExpect(status().isOk());

        // another supplier's key id is not reachable through this supplier
        admin(delete(ADMIN_URL + "/SUP-002/api-keys/" + keyId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("API_KEY_NOT_FOUND"));

        admin(get(ADMIN_URL + "/SUP-ONB1/api-keys"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].active").value(false))
                .andExpect(jsonPath("$[0].keySha256").doesNotExist());
    }

    @Test
    void expiredKeyIsRejected() throws Exception {
        String key = "ssns_expired_test_key_for_it";
        jdbc.update("""
                INSERT INTO supplier_api_key (supplier_id, key_prefix, key_sha256, expires_at)
                SELECT id, 'ssns_expired', ?, now() - interval '1 day' FROM supplier WHERE supplier_code = 'SUP-002'""",
                Hashing.sha256Hex(key.getBytes(StandardCharsets.UTF_8)));
        mockMvc.perform(get(BASE_URL + "/" + UUID.randomUUID()).header(API_KEY_HEADER, key))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    private org.springframework.test.web.servlet.ResultActions admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(ADMIN_KEY_HEADER, ADMIN_KEY));
    }

    private JsonNode json(String body) throws Exception {
        return objectMapper.readTree(body);
    }
}
