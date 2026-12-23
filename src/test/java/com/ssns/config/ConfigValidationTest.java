package com.ssns.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves that an invalid {@code ssns.upload.*} configuration fails the
 * application context at startup instead of surfacing later as a bug.
 */
class ConfigValidationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withUserConfiguration(TestConfig.class);

    private static final String[] VALID_PROPERTIES = {
            "ssns.upload.max-file-size=5MB",
            "ssns.upload.max-rows=10000",
            "ssns.upload.allowed-extensions=csv",
            "ssns.upload.allowed-content-types=text/csv,application/vnd.ms-excel",
            "ssns.upload.required-columns=supplier_code,asn_number"
    };

    @Test
    void contextStartsWithValidProperties() {
        contextRunner.withPropertyValues(VALID_PROPERTIES).run(context -> {
            assertThat(context).hasNotFailed();
            UploadProperties props = context.getBean(UploadProperties.class);
            assertThat(props.maxRows()).isEqualTo(10000);
            assertThat(props.requiredColumns()).contains("supplier_code", "asn_number");
        });
    }

    @Test
    void contextFailsWhenMaxRowsIsZero() {
        contextRunner
                .withPropertyValues(
                        "ssns.upload.max-file-size=5MB",
                        "ssns.upload.max-rows=0",
                        "ssns.upload.allowed-extensions=csv",
                        "ssns.upload.allowed-content-types=text/csv",
                        "ssns.upload.required-columns=supplier_code")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void contextFailsWhenMaxRowsExceedsLimit() {
        contextRunner
                .withPropertyValues(
                        "ssns.upload.max-file-size=5MB",
                        "ssns.upload.max-rows=100001",
                        "ssns.upload.allowed-extensions=csv",
                        "ssns.upload.allowed-content-types=text/csv",
                        "ssns.upload.required-columns=supplier_code")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void contextFailsWhenMaxFileSizeMissing() {
        contextRunner
                .withPropertyValues(
                        "ssns.upload.max-rows=10000",
                        "ssns.upload.allowed-extensions=csv",
                        "ssns.upload.allowed-content-types=text/csv",
                        "ssns.upload.required-columns=supplier_code")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void contextFailsWhenRequiredColumnsEmpty() {
        contextRunner
                .withPropertyValues(
                        "ssns.upload.max-file-size=5MB",
                        "ssns.upload.max-rows=10000",
                        "ssns.upload.allowed-extensions=csv",
                        "ssns.upload.allowed-content-types=text/csv")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void adminKeyHashMustBeLowercaseSha256OrBlank() {
        ApplicationContextRunner admin = new ApplicationContextRunner().withUserConfiguration(AdminConfig.class);
        admin.withPropertyValues("ssns.admin.api-key-sha256=" + "a".repeat(64))
                .run(context -> assertThat(context.getBean(AdminProperties.class).enabled()).isTrue());
        admin.withPropertyValues("ssns.admin.api-key-sha256=")
                .run(context -> assertThat(context.getBean(AdminProperties.class).enabled()).isFalse());
        admin.withPropertyValues("ssns.admin.api-key-sha256=ssns_admin_local_key")
                .run(context -> assertThat(context).hasFailed());
    }

    @EnableConfigurationProperties(UploadProperties.class)
    static class TestConfig {
    }

    @EnableConfigurationProperties(AdminProperties.class)
    static class AdminConfig {
    }
}
