package com.ssns.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Swagger UI is served at /swagger-ui.html, the spec at /v3/api-docs. Use "Authorize" to set the keys. */
@Configuration
public class OpenApiConfig {

    public static final String SUPPLIER_API_KEY_SCHEME = "supplierApiKey";
    public static final String ADMIN_API_KEY_SCHEME = "adminApiKey";

    @Bean
    OpenAPI ssnsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Supplier Shipment Notice Service (SSNS)")
                        .version("v1")
                        .description("Suppliers upload ASN CSV files. Valid rows become shipments; invalid rows are "
                                + "rejected with a reason code. Supplier endpoints need an X-API-Key issued during "
                                + "onboarding; the admin onboarding endpoints need X-Admin-Key."))
                .components(new Components()
                        .addSecuritySchemes(SUPPLIER_API_KEY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")
                                .description("Per-supplier API key issued by POST /api/v1/admin/suppliers/{code}/api-keys. "
                                        + "Local/test key for SUP-001: ssns_sup001_local_test_key"))
                        .addSecuritySchemes(ADMIN_API_KEY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-Admin-Key")
                                .description("Operations/admin key for supplier onboarding. "
                                        + "Local/test value: ssns_admin_local_key")));
    }
}
