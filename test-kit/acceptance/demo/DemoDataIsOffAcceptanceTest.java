package io.github.huyxlieu.cattree;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** CAT-11. Without the setting, a start brings nobody. Claude wrote this file. */
@Tag("acceptance")
@Tag("demo")
@TestPropertySource(properties = "cattree.demo-data=false")
class DemoDataIsOffAcceptanceTest extends ApiTest {

    @Autowired
    ApplicationContext app;

    @BeforeEach
    void startWithAnEmptyDatabase() {
        DemoDataAcceptanceTest.empty(this);
    }

    @Test
    void withoutTheSettingAnEmptyDatabaseStaysEmpty() throws Exception {
        DemoDataAcceptanceTest.start(app);

        assertThat(DemoDataAcceptanceTest.counts(this)).as("users, venues, events").containsExactly(0, 0, 0);
    }
}
