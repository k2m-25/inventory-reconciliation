package com.example.inventorySync;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.io.IOException;

@Configuration
public class PostgresConfig {

    @Bean(destroyMethod = "close")
    public EmbeddedPostgres embeddedPostgres() throws IOException {
        return EmbeddedPostgres.builder().
                setServerConfig("shared_buffers", "64MB").
                setServerConfig("work_mem", "16MB").
                setServerConfig("maintenance_work_mem", "32MB").
                setServerConfig("fsync", "off").
                setServerConfig("synchronous_commit", "off").
                start();

    }

    @Bean(destroyMethod = "close")
    @Primary
    public DataSource dataSource(EmbeddedPostgres embeddedPostgres) {
        String jdbcUrl = String.format(
                "jdbc:postgresql://localhost:%d/postgres?reWriteBatchedInserts=true&prepareThreshold=5&loggerLevel=OFF",
                embeddedPostgres.getPort()
        );

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername("postgres");
        config.setPassword("postgres");
        config.setDriverClassName("org.postgresql.Driver");
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(1);
        config.setPoolName("DawnEmbeddedHikariPool");

        System.out.println("embedded port  " + jdbcUrl);

        return new HikariDataSource(config);
    }
}
