package com.orderflow.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Requests allowed per minute for the abuse-prone endpoints. Login and registration are keyed by
 * client IP (the caller is anonymous); checkout is keyed by the logged-in user.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(boolean enabled, int loginPerMinute, int registerPerMinute, int checkoutPerMinute) {
}
