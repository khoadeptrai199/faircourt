package com.faircourt.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.auth.signup.SignupProperties;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** TC-26: the signup switch is off by default, on in the local profile, and not set in the staging profile. */
class SignupSwitchConfigTest {

    private static Object read(String file, String key) throws IOException {
        ClassPathResource resource = new ClassPathResource(file);
        try (InputStream ignored = resource.getInputStream()) {
            for (PropertySource<?> source : new YamlPropertySourceLoader().load(file, resource)) {
                Object value = source.getProperty(key);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    @Test
    void theSwitchIsFalseByDefaultTrueInLocalAndAbsentInStaging() throws Exception {
        assertThat(read("application.yaml", "faircourt.signup.enabled")).isEqualTo(false);
        assertThat(read("application-local.yaml", "faircourt.signup.enabled")).isEqualTo(true);
        assertThat(read("application-staging.yaml", "faircourt.signup.enabled")).isNull();
    }

    @Test
    void anUnsetSwitchCountsAsOff() {
        assertThat(new SignupProperties(null).enabled()).isFalse();
        assertThat(Map.of("k", new SignupProperties(true)).get("k").enabled()).isTrue();
    }
}
