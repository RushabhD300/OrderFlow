package com.example.ecommerce;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.example.ecommerce.support.TestProfiles;

@SpringBootTest
@ActiveProfiles(resolver = TestProfiles.class)
class EcommerceApplicationTests {

	@Test
	void contextLoads() {
	}

}
