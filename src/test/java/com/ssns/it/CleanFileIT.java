package com.ssns.it;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Clean file (SYSTEM_DESIGN.md 9.1) and supplier-level checks (9.5) against a real database. */
class CleanFileIT extends AbstractPostgresIT {

    @Test
    void cleanFileIsFullyAccepted() throws Exception {
        upload("SUP-002", csvResource("clean_sup002.csv"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outcome").value("ACCEPTED"))
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.acceptedRows").value(3))
                .andExpect(jsonPath("$.rejectedRows").value(0))
                .andExpect(jsonPath("$.shipments.length()").value(2))
                .andExpect(jsonPath("$.shipments[0].asnNumber").value("ASN-B-001"))
                .andExpect(jsonPath("$.shipments[0].lines").value(2))
                .andExpect(jsonPath("$.shipments[1].asnNumber").value("ASN-B-002"))
                .andExpect(jsonPath("$.shipments[1].lines").value(1));

        assertThat(shippedQty("PO-2001", 1)).isEqualTo(60);
        assertThat(shippedQty("PO-2001", 2)).isEqualTo(10);
        assertThat(shippedQty("PO-2002", 1)).isEqualTo(500); // seed already had 300 shipped
    }

    @Test
    void inactiveSupplierIsForbidden() throws Exception {
        upload("SUP-003", csvResource("clean_sup002.csv"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPPLIER_INACTIVE"));
    }

    @Test
    void unknownApiKeyIsUnauthorized() throws Exception {
        upload("SUP-999", csvResource("clean_sup002.csv"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    @Test
    void missingApiKeyIsUnauthorized() throws Exception {
        mockMvc.perform(multipart(BASE_URL).file(csvResource("clean_sup002.csv")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    @Test
    void revokedApiKeyIsUnauthorized() throws Exception {
        mockMvc.perform(multipart(BASE_URL).file(csvResource("clean_sup002.csv"))
                        .header(API_KEY_HEADER, "ssns_sup001_revoked_key"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    @Test
    void unknownFileIdIsNotFound() throws Exception {
        mockMvc.perform(get(BASE_URL + "/" + UUID.randomUUID()).header(API_KEY_HEADER, apiKey("SUP-001")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test
    void swaggerSpecIsServed() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Supplier Shipment Notice Service (SSNS)"))
                .andExpect(jsonPath("$.paths['/api/v1/shipment-notices/{fileId}/rejects']").exists());
    }
}
