package com.orderflow;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.orderflow.support.TestProfiles;

@SpringBootTest
@ActiveProfiles(resolver = TestProfiles.class)
class OrderFlowApplicationTests {

	@Test
	void contextLoads() {
	}

}
