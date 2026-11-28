package com.orderflow.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/** Caffeine in-process caches; names and limits are in application.properties (spring.cache.*). */
@Configuration
@EnableCaching
public class CacheConfig {
}
