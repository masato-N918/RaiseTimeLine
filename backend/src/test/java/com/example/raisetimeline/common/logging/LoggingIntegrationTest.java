package com.example.raisetimeline.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** 実際に出るログ（JSON）の形と、出してはいけない値が出ないこと（docs/09_logging.md）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class LoggingIntegrationTest {

  private static final String EMAIL = "logging_test@example.com";
  private static final String PASSWORD = "passw0rd-Secret-123";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM follows");
    jdbcTemplate.update("DELETE FROM posts");
    jdbcTemplate.update("DELETE FROM users");
  }

  @Test
  void returnsGivenRequestIdAndWritesAccessLog(CapturedOutput output) throws Exception {
    mockMvc
        .perform(get("/api/v1/auth/me").header(RequestLoggingFilter.REQUEST_ID_HEADER, "req-001"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(RequestLoggingFilter.REQUEST_ID_HEADER, "req-001"));

    Map<String, Object> access = findEvent(output, "http.access");
    assertThat(access)
        .containsEntry("requestId", "req-001")
        .containsEntry("method", "GET")
        .containsEntry("path", "/api/v1/auth/me")
        .containsEntry("status", 401)
        .containsKey("durationMs")
        .doesNotContainKey("userId");
    // 時刻は +09:00 付きの日本時間（docs/09_logging.md 3章）
    String timestamp = (String) access.get("@timestamp");
    assertThat(timestamp).endsWith("+09:00");
    assertThat(OffsetDateTime.parse(timestamp)).isNotNull();
  }

  @Test
  void generatesRequestIdWhenNotGiven() throws Exception {
    String requestId =
        mockMvc
            .perform(get("/api/v1/auth/me"))
            .andReturn()
            .getResponse()
            .getHeader(RequestLoggingFilter.REQUEST_ID_HEADER);

    assertThat(requestId).isNotBlank();
  }

  @Test
  void accessLogExcludesQueryString(CapturedOutput output) throws Exception {
    mockMvc.perform(get("/api/v1/users").queryParam("q", "secret-keyword"));

    assertThat(findEvent(output, "http.access")).containsEntry("path", "/api/v1/users");
    assertThat(output.getOut()).doesNotContain("secret-keyword");
  }

  @Test
  void loginFailureDoesNotLogPasswordOrEmail(CapturedOutput output) throws Exception {
    register();

    login("wrong-Password-999").andExpect(status().isUnauthorized());

    assertThat(findEvent(output, "auth.login.failure")).containsEntry("log.level", "WARN");
    assertThat(output.getOut())
        .doesNotContain("wrong-Password-999")
        .doesNotContain(PASSWORD)
        .doesNotContain(EMAIL);
  }

  @Test
  void authenticatedRequestHasUserIdInAccessLog(CapturedOutput output) throws Exception {
    String body = register().getResponse().getContentAsString();
    String token = JsonPath.read(body, "$.accessToken");
    String userId = String.valueOf(jdbcTemplate.queryForObject("SELECT id FROM users", Long.class));

    assertThat(findEvent(output, "auth.register")).containsEntry("userId", userId);

    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk());

    Map<String, Object> access =
        events(output, "http.access").stream()
            .filter(e -> "/api/v1/auth/me".equals(e.get("path")))
            .findFirst()
            .orElseThrow();
    assertThat(access).containsEntry("userId", userId).containsEntry("status", 200);
    assertThat(output.getOut()).doesNotContain(token).doesNotContain(PASSWORD);
  }

  private MvcResult register() throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"username":"logging_test","displayName":"ログ","email":"%s","password":"%s"}
                    """
                        .formatted(EMAIL, PASSWORD)))
        .andExpect(status().isCreated())
        .andReturn();
  }

  private ResultActions login(String password) throws Exception {
    return mockMvc.perform(
        post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"email":"%s","password":"%s"}
                """
                    .formatted(EMAIL, password)));
  }

  private static Map<String, Object> findEvent(CapturedOutput output, String event) {
    List<Map<String, Object>> found = events(output, event);
    assertThat(found).as("event=%s のログ", event).isNotEmpty();
    return found.getLast();
  }

  /** 出力のうち JSON の行を読み、event が一致するものを返す。log.level は "log.level" のキーにまとめる。 */
  private static List<Map<String, Object>> events(CapturedOutput output, String event) {
    return output
        .getOut()
        .lines()
        .filter(line -> line.startsWith("{"))
        .map(line -> {
          Map<String, Object> json = JsonPath.parse(line).json();
          Object level = JsonPath.parse(line).read("$.log.level");
          json.put("log.level", level);
          return json;
        })
        .filter(json -> event.equals(json.get("event")))
        .toList();
  }
}
