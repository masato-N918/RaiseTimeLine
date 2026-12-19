package com.example.raisetimeline.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** ローカル開発のフロント（別オリジン）から、リフレッシュトークンの Cookie 付きで API を呼べること。 */
@SpringBootTest(properties = "app.cors.allowed-origins=http://localhost:5173")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CorsTest {

  @Autowired MockMvc mockMvc;

  @Test
  void allowsCredentialsForConfiguredOrigin() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/auth/refresh")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
        .andExpect(status().isOk())
        .andExpect(
            header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
        .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
  }

  /** 問い合わせのときにログと照合できるよう、フロントから X-Request-Id を読める（docs/09_logging.md 5章）。 */
  @Test
  void exposesRequestIdHeader() throws Exception {
    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.ORIGIN, "http://localhost:5173"))
        .andExpect(header().exists("X-Request-Id"))
        .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "X-Request-Id"));
  }

  @Test
  void rejectsOtherOrigin() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/auth/refresh")
                .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
        .andExpect(status().isForbidden());
  }
}
