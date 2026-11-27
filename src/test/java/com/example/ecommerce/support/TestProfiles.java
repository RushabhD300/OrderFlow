package com.example.ecommerce.support;

import org.springframework.test.context.ActiveProfilesResolver;

/**
 * Tests run on in-memory H2 by default. Set {@code -Dit.db=mysql} (or env {@code IT_DB=mysql})
 * to add the "mysql" profile and run the same tests on real MySQL; see application-mysql.properties.
 */
public class TestProfiles implements ActiveProfilesResolver {

    @Override
    public String[] resolve(Class<?> testClass) {
        String db = System.getProperty("it.db", System.getenv("IT_DB"));
        return "mysql".equalsIgnoreCase(db) ? new String[] { "test", "mysql" } : new String[] { "test" };
    }
}
