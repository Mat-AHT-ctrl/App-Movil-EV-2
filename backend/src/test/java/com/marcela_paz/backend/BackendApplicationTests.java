package com.marcela_paz.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Arranque del contexto con una BD H2 en memoria: no toca la BD de
 * desarrollo (archivo) ni la de producción.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:contexto_test;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.reset.demo=true"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
