package com.ssns.api;

import com.ssns.common.Hashing;
import com.ssns.config.AdminProperties;
import com.ssns.config.UploadProperties;
import com.ssns.domain.FileOutcome;
import com.ssns.domain.Supplier;
import com.ssns.domain.SupplierApiKey;
import com.ssns.ingestion.CsvParser;
import com.ssns.ingestion.FileValidator;
import com.ssns.ingestion.IngestionResult;
import com.ssns.ingestion.ShipmentIngestionService;
import com.ssns.ingestion.ShipmentNoticeQueryService;
import com.ssns.ingestion.ShipmentSummary;
import com.ssns.ingestion.SupplierResolver;
import com.ssns.ingestion.ValidatedFile;
import com.ssns.repository.SupplierApiKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ShipmentNoticeController.class)
@Import({SupplierResolver.class, FileValidator.class, CsvParser.class,
        ShipmentNoticeControllerTest.UploadConfig.class})
class ShipmentNoticeControllerTest {

    @EnableConfigurationProperties({UploadProperties.class, AdminProperties.class})
    static class UploadConfig {
    }

    private static final String URL = "/api/v1/shipment-notices";
    private static final String API_KEY = "X-API-Key";
    private static final String CSV =
            "supplier_code,asn_number,po_number,po_line,item_code,quantity,ship_date,expected_delivery_date,carrier\n"
                    + "SUP-001,ASN-1,PO-1001,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SupplierApiKeyRepository apiKeys;

    @MockitoBean
    private ShipmentIngestionService ingestionService;

    @MockitoBean
    private ShipmentNoticeQueryService queryService;

    @BeforeEach
    void setUp() {
        given(apiKeys.findWithSupplierByKeySha256(anyString())).willReturn(Optional.empty());
        given(apiKeys.findWithSupplierByKeySha256(sha256("key-001")))
                .willReturn(Optional.of(key(new Supplier("SUP-001", "Acme", true))));
        given(apiKeys.findWithSupplierByKeySha256(sha256("key-003")))
                .willReturn(Optional.of(key(new Supplier("SUP-003", "Dormant", false))));
    }

    private static SupplierApiKey key(Supplier supplier) {
        return new SupplierApiKey(supplier, "key-", "0".repeat(64), null);
    }

    private static String sha256(String key) {
        return Hashing.sha256Hex(key.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void missingApiKeyIs401() throws Exception {
        mvc.perform(multipart(URL).file(csv("a.csv", CSV)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    @Test
    void unknownApiKeyIs401() throws Exception {
        mvc.perform(multipart(URL).file(csv("a.csv", CSV)).header(API_KEY, "key-999"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("API_KEY_INVALID"));
    }

    @Test
    void inactiveSupplierIs403() throws Exception {
        mvc.perform(multipart(URL).file(csv("a.csv", CSV)).header(API_KEY, "key-003"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SUPPLIER_INACTIVE"));
    }

    @Test
    void wrongTypeIs415WithProblemDetailShape() throws Exception {
        mvc.perform(multipart(URL).file(csv("notice.txt", CSV)).header(API_KEY, "key-001"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.type").value("https://ssns.example/errors/file-type-invalid"))
                .andExpect(jsonPath("$.title").value("File type invalid"))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.code").value("FILE_TYPE_INVALID"));
    }

    @Test
    void missingColumnsAreListedInResponse() throws Exception {
        mvc.perform(multipart(URL).file(csv("a.csv", "supplier_code,asn_number\nSUP-001,A\n"))
                        .header(API_KEY, "key-001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUIRED_COLUMNS"))
                .andExpect(jsonPath("$.missingColumns.length()").value(7));
    }

    @Test
    void missingFilePartIs400() throws Exception {
        mvc.perform(multipart(URL).header(API_KEY, "key-001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FILE_EMPTY"));
    }

    @Test
    void validFileIsIngestedAndReturns201() throws Exception {
        var shipmentFile = new com.ssns.domain.ShipmentFile(new Supplier("SUP-001", "Acme", true), "a.csv",
                "text/csv", CSV.length(), "a".repeat(64), FileOutcome.ACCEPTED, 1, 1, 0);
        ReflectionTestUtils.setField(shipmentFile, "publicId", UUID.randomUUID());
        given(ingestionService.ingest(any(Supplier.class), any(ValidatedFile.class)))
                .willReturn(new IngestionResult(shipmentFile, List.of(new ShipmentSummary("ASN-1", 1))));

        mvc.perform(multipart(URL).file(csv("a.csv", CSV)).header(API_KEY, "key-001"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outcome").value("ACCEPTED"))
                .andExpect(jsonPath("$.totalRows").value(1))
                .andExpect(jsonPath("$.acceptedRows").value(1))
                .andExpect(jsonPath("$.shipments[0].asnNumber").value("ASN-1"));
    }

    private static MockMultipartFile csv(String name, String body) {
        return new MockMultipartFile("file", name, "text/csv", body.getBytes(StandardCharsets.UTF_8));
    }
}
