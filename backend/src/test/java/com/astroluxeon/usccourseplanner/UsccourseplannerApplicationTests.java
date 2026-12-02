package com.astroluxeon.usccourseplanner;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "catalog.load-on-startup=true"
})
class UsccourseplannerApplicationTests {

	@Test
	void contextLoads() {
	}

}
