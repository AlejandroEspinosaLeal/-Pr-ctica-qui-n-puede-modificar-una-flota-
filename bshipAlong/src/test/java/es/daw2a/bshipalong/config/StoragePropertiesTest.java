package es.daw2a.bshipalong.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.storage.avatars-path=./test-avatars")
class StoragePropertiesTest {
    @Autowired StorageProperties storage;

    @Test
    void propertiesCanBeOverridden() {
        assertThat(storage.avatarsPath()).isEqualTo("./test-avatars");
    }

}