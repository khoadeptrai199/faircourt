package com.faircourt.playmatch;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.testsupport.SecretFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Secrets from files (Security baseline, design 5.7; plan TC-20). Covered: this service's application.yaml imports the
 * configuration tree at /run/secrets/, a file in a configuration tree wins over the environment value, and without
 * a file the environment value is used. Not covered here: a real Docker secret mounted into a container (checked by
 * hand when the deployed Compose file exists).
 */
class SecretFileIT {

    @TempDir
    Path secrets;

    @Test
    void applicationYamlImportsTheSecretsFolderAsAnOptionalConfigurationTree() {
        assertThat(SecretFiles.configImportOfApplicationYaml()).isEqualTo("optional:configtree:/run/secrets/");
    }

    @Test
    void aMountedSecretFileWinsOverTheEnvironmentVariable() throws IOException {
        Files.writeString(secrets.resolve("spring.datasource.password"), "password-from-file");

        assertThat(SecretFiles.datasourcePassword(secrets, "wrong-password-from-environment"))
                .isEqualTo("password-from-file");
    }

    @Test
    void withoutASecretFileTheEnvironmentVariableIsUsed() {
        assertThat(SecretFiles.datasourcePassword(secrets, "password-from-environment"))
                .isEqualTo("password-from-environment");
    }
}
