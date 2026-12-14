package es.daw2a.bshipalong.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialMigrationTest {
    @Test
    void migrationPreservesExistingAccountsWithoutInventingPasswords() throws Exception {
        String url = "jdbc:h2:mem:credentialMigration;DB_CLOSE_DELAY=-1";
        Flyway.configure().dataSource(url, "sa", "").target("5").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("insert into app_user(username) values ('legacy')");
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var result = statement.executeQuery("select username, password_hash from app_user")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString("username")).isEqualTo("legacy");
            assertThat(result.getString("password_hash")).isNull();
            assertThat(result.next()).isFalse();
        }
    }
}
