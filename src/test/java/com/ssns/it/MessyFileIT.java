package com.ssns.it;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The end-to-end acceptance test from SYSTEM_DESIGN.md section 9.4. */
class MessyFileIT extends AbstractPostgresIT {

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void messyFileIsPartiallyAcceptedAndReuploadIsRejectedAsDuplicate() throws Exception {
        MockMultipartFile messy = csvResource("messy_sup001.csv");

        // --- upload -------------------------------------------------------------------------
        String body = upload("SUP-001", messy)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outcome").value("PARTIALLY_ACCEPTED"))
                .andExpect(jsonPath("$.totalRows").value(23))
                .andExpect(jsonPath("$.acceptedRows").value(6))
                .andExpect(jsonPath("$.rejectedRows").value(17))
                .andExpect(jsonPath("$.shipments.length()").value(3))
                .andExpect(jsonPath("$.shipments[0].asnNumber").value("ASN-A-001"))
                .andExpect(jsonPath("$.shipments[0].lines").value(2))
                .andExpect(jsonPath("$.shipments[1].asnNumber").value("ASN-A-002"))
                .andExpect(jsonPath("$.shipments[1].lines").value(2))
                .andExpect(jsonPath("$.shipments[2].asnNumber").value("ASN-A-006"))
                .andExpect(jsonPath("$.shipments[2].lines").value(2))
                .andReturn().getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(body);
        String fileId = json.get("fileId").asText();
        assertThat(fileId).matches("[0-9a-f-]{36}");
        assertThat(json.get("rejectsUrl").asText()).isEqualTo(BASE_URL + "/" + fileId + "/rejects");

        // --- reject breakdown ---------------------------------------------------------------
        Map<String, Integer> byReason = new HashMap<>();
        jdbc.query("""
                SELECT r.reason_code, COUNT(*) AS n FROM shipment_reject r
                JOIN shipment_file f ON f.id = r.shipment_file_id
                WHERE f.public_id = ?::uuid GROUP BY r.reason_code""",
                rs -> { byReason.put(rs.getString("reason_code"), rs.getInt("n")); }, fileId);
        assertThat(byReason).containsOnly(
                Map.entry("QTY_EXCEEDS_OPEN", 3),
                Map.entry("PO_NOT_OPEN", 2),
                Map.entry("DUPLICATE_LINE", 1),
                Map.entry("PO_NOT_FOUND", 1),
                Map.entry("PO_LINE_NOT_FOUND", 1),
                Map.entry("ITEM_NOT_ON_PO", 1),
                Map.entry("PO_SUPPLIER_MISMATCH", 1),
                Map.entry("REQUIRED_FIELD_MISSING", 1),
                Map.entry("INVALID_FORMAT", 1),
                Map.entry("INVALID_QUANTITY", 1),
                Map.entry("HEADER_INCONSISTENT", 1),
                Map.entry("SUPPLIER_MISMATCH", 1),
                Map.entry("INVALID_DATE_RANGE", 1),
                Map.entry("ASN_ALREADY_EXISTS", 1));

        List<Integer> rejectedLines = jdbc.queryForList("""
                SELECT r.source_line_number FROM shipment_reject r
                JOIN shipment_file f ON f.id = r.shipment_file_id
                WHERE f.public_id = ?::uuid ORDER BY r.source_line_number""", Integer.class, fileId);
        assertThat(rejectedLines).containsExactly(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 17, 18, 19, 20, 21, 23);

        Map<String, Object> line13 = jdbc.queryForMap("""
                SELECT r.reason_code, r.field_name, r.original_value, r.raw_line FROM shipment_reject r
                JOIN shipment_file f ON f.id = r.shipment_file_id
                WHERE f.public_id = ?::uuid AND r.source_line_number = 13""", fileId);
        assertThat(line13.get("reason_code")).isEqualTo("INVALID_FORMAT");
        assertThat(line13.get("field_name")).isEqualTo("quantity");
        assertThat(line13.get("original_value")).isEqualTo("abc");
        assertThat((String) line13.get("raw_line")).contains("ASN-A-001", "abc");

        // --- PO quantities ------------------------------------------------------------------
        assertThat(shippedQty("PO-1001", 1)).isEqualTo(100);
        assertThat(shippedQty("PO-1001", 2)).isEqualTo(200);
        assertThat(shippedQty("PO-1001", 3)).isEqualTo(50);
        assertThat(shippedQty("PO-1002", 1)).isEqualTo(38);
        assertThat(shippedQty("PO-1002", 2)).isEqualTo(20);

        List<Integer> acceptedLines = jdbc.queryForList("""
                SELECT sl.source_line_number FROM shipment_line sl
                JOIN shipment s ON s.id = sl.shipment_id
                JOIN shipment_file f ON f.id = s.shipment_file_id
                WHERE f.public_id = ?::uuid ORDER BY sl.source_line_number""", Integer.class, fileId);
        assertThat(acceptedLines).containsExactly(2, 3, 15, 16, 22, 25);

        // --- GET summary + rejects ----------------------------------------------------------
        mockMvc.perform(get(BASE_URL + "/" + fileId).header(API_KEY_HEADER, apiKey("SUP-001")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileId").value(fileId))
                .andExpect(jsonPath("$.outcome").value("PARTIALLY_ACCEPTED"))
                .andExpect(jsonPath("$.acceptedRows").value(6))
                .andExpect(jsonPath("$.shipments.length()").value(3))
                .andExpect(jsonPath("$.shipments[2].asnNumber").value("ASN-A-006"))
                .andExpect(jsonPath("$.shipments[2].lines").value(2));

        mockMvc.perform(get(BASE_URL + "/" + fileId + "/rejects").header(API_KEY_HEADER, apiKey("SUP-001"))
                        .param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(17))
                .andExpect(jsonPath("$.totalPages").value(4))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.rejects.length()").value(5))
                .andExpect(jsonPath("$.rejects[0].line").value(9))
                .andExpect(jsonPath("$.rejects[0].reasonCode").value("PO_LINE_NOT_FOUND"));

        // another supplier cannot see this file
        mockMvc.perform(get(BASE_URL + "/" + fileId).header(API_KEY_HEADER, apiKey("SUP-002")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));

        // --- idempotent re-upload -----------------------------------------------------------
        int files = count("shipment_file");
        int shipments = count("shipment");
        int lines = count("shipment_line");
        int rejects = count("shipment_reject");

        upload("SUP-001", messy)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_FILE"))
                .andExpect(jsonPath("$.existingFileId").value(fileId));

        assertThat(count("shipment_file")).isEqualTo(files);
        assertThat(count("shipment")).isEqualTo(shipments);
        assertThat(count("shipment_line")).isEqualTo(lines);
        assertThat(count("shipment_reject")).isEqualTo(rejects);
        assertThat(shippedQty("PO-1001", 1)).isEqualTo(100);
    }
}
