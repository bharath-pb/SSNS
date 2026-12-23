package com.ssns.it;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.io.UncheckedIOException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * Full-stack tests against a real PostgreSQL 16 (zonky embedded, no Docker needed).
 * One database is shared by every IT in the JVM; Flyway applies schema + seed once.
 * Tests must therefore touch disjoint PO lines / ASNs (see SYSTEM_DESIGN.md section 9).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractPostgresIT {

    static final String API_KEY_HEADER = "X-API-Key";
    static final String ADMIN_KEY_HEADER = "X-Admin-Key";
    /** Public test admin key; its SHA-256 is configured in application-test.yml. */
    static final String ADMIN_KEY = "ssns_admin_local_key";
    static final String BASE_URL = "/api/v1/shipment-notices";

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            EmbeddedPostgres pg = EmbeddedPostgres.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    pg.close();
                } catch (IOException ignored) {
                    // JVM is exiting anyway
                }
            }));
            return pg;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    protected static MockMultipartFile csvResource(String fileName) {
        try {
            byte[] bytes = new ClassPathResource("files/" + fileName).getContentAsByteArray();
            return new MockMultipartFile("file", fileName, "text/csv", bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Seeded test key for SUP-001/002/003 (db/seed/V4__seed_api_keys.sql), e.g. ssns_sup001_local_test_key. */
    protected static String apiKey(String supplierCode) {
        return "ssns_" + supplierCode.replace("-", "").toLowerCase(java.util.Locale.ROOT) + "_local_test_key";
    }

    protected ResultActions upload(String supplierCode, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(BASE_URL).file(file).header(API_KEY_HEADER, apiKey(supplierCode)));
    }

    protected int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    protected int shippedQty(String poNumber, int lineNumber) {
        return jdbc.queryForObject("""
                SELECT pol.shipped_qty FROM purchase_order_line pol
                JOIN purchase_order po ON po.id = pol.purchase_order_id
                WHERE po.po_number = ? AND pol.line_number = ?""", Integer.class, poNumber, lineNumber);
    }
}
