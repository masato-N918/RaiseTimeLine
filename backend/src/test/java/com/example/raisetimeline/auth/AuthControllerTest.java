package com.example.raisetimeline.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 認証 API の結合テスト（F01・F02 の受け入れ条件）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class AuthControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired JwtEncoder jwtEncoder;

  @BeforeEach
  void cleanUp() {
    jdbcTemplate.update("DELETE FROM users");
  }

  // --- F01 ユーザ登録 ---

  @Test
  void registerReturnsTokenUsableForMe() throws Exception {
    String body =
        register("taro_dev", "たろう", "taro@example.com", "passw0rd123")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.expiresIn").value(86400))
            .andExpect(jsonPath("$.user.username").value("taro_dev"))
            .andExpect(jsonPath("$.user.displayName").value("たろう"))
            .andExpect(jsonPath("$.user.avatarUrl").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String token = JsonPath.read(body, "$.accessToken");

    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("taro_dev"))
        .andExpect(jsonPath("$.displayName").value("たろう"));
  }

  @Test
  void registerRejectsUsernameDifferingOnlyInCase() throws Exception {
    register("Taro_Dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    register("taro_dev", "たろう2", "taro2@example.com", "passw0rd123")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"))
        .andExpect(jsonPath("$.message").value("このユーザIDはすでに使われています"));
  }

  @Test
  void registerRejectsEmailDifferingOnlyInCase() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    register("hanako", "はなこ", "TARO@example.com", "passw0rd123")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
  }

  @Test
  void registerStoresHashedPassword() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    String hash =
        jdbcTemplate.queryForObject(
            "SELECT password_hash FROM users WHERE username = 'taro_dev'", String.class);
    assertThat(hash).isNotEqualTo("passw0rd123").startsWith("$2");
  }

  @Test
  void registerRejectsSevenCharacterPassword() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0r")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.details[0].field").value("password"))
        .andExpect(jsonPath("$.details[0].message").value("パスワードは8文字以上で、英字と数字を含めてください"));
    assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class)).isZero();
  }

  @Test
  void registerReturnsFieldErrorsForEachInvalidField() throws Exception {
    register("ab", "   ", "not-an-email", "password")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(hasItem("username")))
        .andExpect(jsonPath("$.details[*].field").value(hasItem("displayName")))
        .andExpect(jsonPath("$.details[*].field").value(hasItem("email")))
        .andExpect(jsonPath("$.details[*].field").value(hasItem("password")));
  }

  @Test
  void registerRejectsReservedUsername() throws Exception {
    register("Admin", "管理者", "admin@example.com", "passw0rd123")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("username"))
        .andExpect(jsonPath("$.details[0].message").value("このユーザIDは使用できません"));
  }

  @Test
  void registerRejectsPasswordOver72Bytes() throws Exception {
    // 全角 25 文字（75 バイト）+ 英数字
    register("taro_dev", "たろう", "taro@example.com", "あ".repeat(25) + "a1")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("password"));
  }

  @Test
  void registerRejectsMalformedJson() throws Exception {
    mockMvc
        .perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  // --- F02 ログイン・認証 ---

  @Test
  void loginSucceedsWithCorrectCredentials() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    login("Taro@Example.com", "passw0rd123")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isString())
        .andExpect(jsonPath("$.expiresIn").value(86400))
        .andExpect(jsonPath("$.user.username").value("taro_dev"));
  }

  @Test
  void loginFailsWithWrongPassword() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    login("taro@example.com", "wrong0pass")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.message").value("メールアドレスまたはパスワードが違います"));
  }

  @Test
  void loginFailsWithUnknownEmail() throws Exception {
    login("nobody@example.com", "passw0rd123")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
  }

  @Test
  void loginRequiresEmailAndPassword() throws Exception {
    login("", "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[*].field").value(hasItem("email")))
        .andExpect(jsonPath("$.details[*].field").value(hasItem("password")));
  }

  @Test
  void meWithoutTokenReturns401() throws Exception {
    mockMvc
        .perform(get("/api/v1/auth/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void meWithTamperedTokenReturns401() throws Exception {
    String token = issueToken(Instant.now().plus(1, ChronoUnit.HOURS));
    String tampered = token.substring(0, token.length() - 2) + "xx";

    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void meWithExpiredTokenReturns401() throws Exception {
    String token = issueToken(Instant.now().minus(2, ChronoUnit.HOURS));

    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void otherApisRequireAuthentication() throws Exception {
    mockMvc
        .perform(get("/api/v1/posts"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void healthCheckIsPublic() throws Exception {
    mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  private ResultActions register(String username, String displayName, String email, String password)
      throws Exception {
    String json =
        """
        {"username":"%s","displayName":"%s","email":"%s","password":"%s"}
        """
            .formatted(username, displayName, email, password);
    return mockMvc.perform(
        post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions login(String email, String password) throws Exception {
    String json =
        """
        {"email":"%s","password":"%s"}
        """
            .formatted(email, password);
    return mockMvc.perform(
        post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private String issueToken(Instant expiresAt) {
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject("1")
            .issuedAt(expiresAt.minus(1, ChronoUnit.DAYS))
            .expiresAt(expiresAt)
            .build();
    return jwtEncoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }
}
