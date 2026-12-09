package com.iiuc.ums.status;

import com.iiuc.ums.status.dto.DatabaseStatus;
import com.iiuc.ums.status.dto.StatusReport;
import com.iiuc.ums.status.service.StatusService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatusServiceTest {

    @Mock
    private DataSource dataSource;
    @Mock
    private Connection connection;
    @Mock
    private DatabaseMetaData metaData;
    @Mock
    private Environment environment;
    @Mock
    private ObjectProvider<BuildProperties> buildProperties;

    private StatusService service;

    @BeforeEach
    void setUp() {
        service = new StatusService(dataSource, environment, buildProperties);
    }

    @Test
    void databaseIsUpWhenConnectionIsValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("MySQL");
        when(metaData.getDatabaseProductVersion()).thenReturn("8.4.0");

        DatabaseStatus status = service.checkDatabase();

        assertThat(status.isUp()).isTrue();
        assertThat(status.product()).isEqualTo("MySQL 8.4.0");
        verify(connection).close(); // connection is returned to the pool
    }

    @Test
    void databaseIsDownWhenConnectionFails() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("Access denied for user 'secret'@'db-host'"));

        DatabaseStatus status = service.checkDatabase();

        assertThat(status.status()).isEqualTo(DatabaseStatus.DOWN);
        assertThat(status.product()).isNull();
        // The public message must not leak usernames, hosts or driver details.
        assertThat(status.message()).doesNotContain("secret").doesNotContain("db-host");
    }

    @Test
    void databaseIsDownWhenPoolCannotStart() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new IllegalStateException("pool failed"));

        assertThat(service.checkDatabase().status()).isEqualTo(DatabaseStatus.DOWN);
    }

    @Test
    void databaseIsDownWhenConnectionIsNotValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(false);

        assertThat(service.checkDatabase().status()).isEqualTo(DatabaseStatus.DOWN);
    }

    @Test
    void reportIsDegradedWhenDatabaseIsDown() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("down"));
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(environment.getProperty("spring.application.name", "iiuc-ums")).thenReturn("iiuc-ums");
        when(buildProperties.getIfAvailable()).thenReturn(null);

        StatusReport report = service.currentStatus();

        assertThat(report.status()).isEqualTo(StatusReport.DEGRADED);
        assertThat(report.isUp()).isFalse();
        assertThat(report.activeProfiles()).containsExactly("default");
        assertThat(report.version()).isEqualTo("development build");
        assertThat(report.javaVersion()).isNotBlank();
    }

    @Test
    void reportIsUpWhenDatabaseIsUp() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("MySQL");
        when(metaData.getDatabaseProductVersion()).thenReturn("8.4.0");
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        when(environment.getProperty("spring.application.name", "iiuc-ums")).thenReturn("iiuc-ums");
        when(buildProperties.getIfAvailable()).thenReturn(null);

        StatusReport report = service.currentStatus();

        assertThat(report.status()).isEqualTo(StatusReport.UP);
        assertThat(report.activeProfiles()).containsExactly("dev");
    }

    @Test
    void formatsDurations() {
        assertThat(StatusService.formatDuration(Duration.ofSeconds(45))).isEqualTo("45s");
        assertThat(StatusService.formatDuration(Duration.ofSeconds(125))).isEqualTo("2m 5s");
        assertThat(StatusService.formatDuration(Duration.ofSeconds(3 * 3600 + 4 * 60 + 5))).isEqualTo("3h 4m 5s");
        assertThat(StatusService.formatDuration(Duration.ofHours(50).plusMinutes(7))).isEqualTo("2d 2h 7m");
        assertThat(StatusService.formatDuration(Duration.ofSeconds(-5))).isEqualTo("0s");
    }
}
