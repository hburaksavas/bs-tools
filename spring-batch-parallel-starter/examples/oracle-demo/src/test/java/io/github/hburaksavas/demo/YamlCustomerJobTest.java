package io.github.hburaksavas.demo;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = DemoApplication.class, properties = {
        "spring.batch.job.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:yaml;MODE=Oracle;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles(value = {"h2", "yaml"}, inheritProfiles = false)
class YamlCustomerJobTest extends SqlCustomerJobTest {}
