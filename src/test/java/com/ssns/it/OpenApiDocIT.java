package com.ssns.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Guards the Swagger examples: every endpoint documents each validation outcome as real JSON. */
class OpenApiDocIT extends AbstractPostgresIT {

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void everyEndpointDocumentsValidationExamples() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode paths = objectMapper.readTree(body).path("paths");

        JsonNode upload = paths.path(BASE_URL).path("post").path("responses");
        assertThat(upload.fieldNames()).toIterable()
                .contains("201", "400", "401", "403", "409", "413", "415");
        assertThat(problemExamples(upload, "400").fieldNames()).toIterable().contains(
                "FILE_EMPTY (0 bytes)", "ENCODING_INVALID", "CSV_MALFORMED",
                "MISSING_REQUIRED_COLUMNS", "TOO_MANY_ROWS");
        assertThat(problemExamples(upload, "401").path("API_KEY_INVALID").path("value").path("code").asText())
                .isEqualTo("API_KEY_INVALID");

        JsonNode summary = paths.path(BASE_URL + "/{fileId}").path("get").path("responses");
        assertThat(summary.fieldNames()).toIterable().contains("200", "400", "401", "403", "404");
        assertThat(problemExamples(summary, "404").path("FILE_NOT_FOUND").path("value").path("status").asInt())
                .isEqualTo(404);

        JsonNode rejects = paths.path(BASE_URL + "/{fileId}/rejects").path("get").path("responses");
        assertThat(rejects.fieldNames()).toIterable().contains("200", "400", "401", "403", "404");
        assertThat(rejects.path("200").path("content").path("application/json").path("examples")
                .path("Every reason code (messy_sup001.csv)").path("value").path("rejects").size())
                .isEqualTo(17);

        JsonNode admin = paths.path("/api/v1/admin/suppliers");
        assertThat(admin.path("post").path("responses").fieldNames()).toIterable()
                .contains("201", "400", "401", "409");
        assertThat(problemExamples(admin.path("post").path("responses"), "401").path("ADMIN_UNAUTHORIZED")
                .path("value").path("code").asText()).isEqualTo("ADMIN_UNAUTHORIZED");
        assertThat(paths.path("/api/v1/admin/suppliers/{supplierCode}/api-keys").path("post").path("responses")
                .path("201").path("content").path("application/json").path("examples").path("Issued")
                .path("value").path("apiKey").asText()).startsWith("ssns_");

        JsonNode schemes = objectMapper.readTree(body).path("components").path("securitySchemes");
        assertThat(schemes.path("supplierApiKey").path("name").asText()).isEqualTo("X-API-Key");
        assertThat(schemes.path("adminApiKey").path("name").asText()).isEqualTo("X-Admin-Key");
        assertThat(paths.path(BASE_URL).path("post").path("security").get(0).has("supplierApiKey")).isTrue();
        assertThat(admin.path("get").path("security").get(0).has("adminApiKey")).isTrue();
    }

    private static JsonNode problemExamples(JsonNode responses, String status) {
        return responses.path(status).path("content").path("application/problem+json").path("examples");
    }
}
