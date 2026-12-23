package com.ssns.onboarding;

import com.ssns.common.ErrorCode;
import com.ssns.common.Hashing;
import com.ssns.common.SsnsException;
import com.ssns.config.AdminProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Guards the onboarding API with the {@code X-Admin-Key} header (constant-time hash comparison).
 * Runs as an interceptor so it rejects the call before the request body is bound or validated.
 */
@Component
public class AdminAuthenticator implements HandlerInterceptor {

    public static final String ADMIN_KEY_HEADER = "X-Admin-Key";
    public static final String ADMIN_PATH_PATTERN = "/api/v1/admin/**";
    private static final Logger log = LoggerFactory.getLogger(AdminAuthenticator.class);

    private final AdminProperties properties;

    public AdminAuthenticator(AdminProperties properties) {
        this.properties = properties;
        if (!properties.enabled()) {
            log.warn("ssns.admin.api-key-sha256 is not set: the admin (onboarding) API is disabled.");
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        requireAdmin(request.getHeader(ADMIN_KEY_HEADER));
        return true;
    }

    public void requireAdmin(String adminKey) {
        if (!properties.enabled() || !StringUtils.hasText(adminKey)) {
            throw unauthorized();
        }
        byte[] presented = Hashing.sha256Hex(adminKey.trim().getBytes(StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.US_ASCII);
        byte[] expected = properties.apiKeySha256().getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(presented, expected)) {
            throw unauthorized();
        }
    }

    private static SsnsException unauthorized() {
        return new SsnsException(ErrorCode.ADMIN_UNAUTHORIZED, "A valid X-Admin-Key header is required.");
    }
}
