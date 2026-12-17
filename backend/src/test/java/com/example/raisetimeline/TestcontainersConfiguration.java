package com.example.raisetimeline;

import com.example.raisetimeline.storage.InMemoryImageStorage;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** テスト用の PostgreSQL 18 を Testcontainers で起動する。画像の保存先はメモリ上のものに差し替える。 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer("postgres:18");
  }

  @Bean
  @Primary
  InMemoryImageStorage inMemoryImageStorage() {
    return new InMemoryImageStorage();
  }
}
