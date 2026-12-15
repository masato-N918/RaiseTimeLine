package com.example.raisetimeline.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.springframework.test.web.servlet.MvcResult;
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
    // follows は users を参照し、posts と違って連鎖削除されないので先に消す
    jdbcTemplate.update("DELETE FROM follows");
    jdbcTemplate.update("DELETE FROM posts");
    jdbcTemplate.update("DELETE FROM users");
  }

  // --- F01 ユーザ登録 ---

  @Test
  void registerReturnsTokenUsableForMe() throws Exception {
    String body =
        register("taro_dev", "たろう", "taro@example.com", "passw0rd123")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.expiresIn").value(900))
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
        .andExpect(jsonPath("$.expiresIn").value(900))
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

  // --- F02 リフレッシュトークン・ログアウト ---

  @Test
  void loginSetsHttpOnlyRefreshCookie() throws Exception {
    register("taro_dev", "たろう", "taro@example.com", "passw0rd123").andExpect(status().isCreated());

    String setCookie =
        login("taro@example.com", "passw0rd123")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.refreshToken").doesNotExist())
            .andReturn()
            .getResponse()
            .getHeader(HttpHeaders.SET_COOKIE);

    assertThat(setCookie)
        .startsWith("refresh_token=")
        .contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=1209600");
  }

  @Test
  void refreshStoresOnlyHashOfToken() throws Exception {
    String token = refreshCookieOf(registerTaro());

    String stored =
        jdbcTemplate.queryForObject("SELECT token_hash FROM refresh_tokens", String.class);
    assertThat(stored).hasSize(64).isNotEqualTo(token);
  }

  @Test
  void refreshRotatesTokenAndReturnsNewAccessToken() throws Exception {
    String oldToken = refreshCookieOf(registerTaro());

    MvcResult result =
        refresh(oldToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.expiresIn").value(900))
            .andExpect(jsonPath("$.user.username").value("taro_dev"))
            .andReturn();
    String newToken = refreshCookieOf(result);
    String accessToken = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");

    assertThat(newToken).isNotEqualTo(oldToken);
    mockMvc
        .perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isOk());
    refresh(newToken).andExpect(status().isOk());
  }

  @Test
  void refreshWithoutCookieReturns401() throws Exception {
    mockMvc
        .perform(post("/api/v1/auth/refresh"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void refreshWithUnknownTokenReturns401AndClearsCookie() throws Exception {
    refresh("unknown-token")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
  }

  @Test
  void refreshWithExpiredTokenReturns401() throws Exception {
    String token = refreshCookieOf(registerTaro());
    jdbcTemplate.update("UPDATE refresh_tokens SET expires_at = now() - interval '1 second'");

    refresh(token).andExpect(status().isUnauthorized());
  }

  @Test
  void reusingRotatedTokenRevokesWholeFamily() throws Exception {
    String first = refreshCookieOf(registerTaro());
    String second = refreshCookieOf(refresh(first).andExpect(status().isOk()).andReturn());

    // 一度使ったトークンがもう一度送られた＝盗まれた可能性がある
    refresh(first).andExpect(status().isUnauthorized());

    // 正規のユーザが持っている最新のトークンも使えなくなる
    refresh(second).andExpect(status().isUnauthorized());
  }

  @Test
  void reuseDetectionDoesNotAffectOtherLogins() throws Exception {
    String first = refreshCookieOf(registerTaro());
    refresh(first).andExpect(status().isOk());
    String otherDevice = refreshCookieOf(login("taro@example.com", "passw0rd123").andReturn());

    refresh(first).andExpect(status().isUnauthorized());

    refresh(otherDevice).andExpect(status().isOk());
  }

  @Test
  void logoutRevokesTokenAndClearsCookie() throws Exception {
    String token = refreshCookieOf(registerTaro());

    mockMvc
        .perform(post("/api/v1/auth/logout").cookie(new Cookie("refresh_token", token)))
        .andExpect(status().isNoContent())
        .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

    refresh(token).andExpect(status().isUnauthorized());
  }

  @Test
  void logoutWithoutCookieIsNoContent() throws Exception {
    mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isNoContent());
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

  private MvcResult registerTaro() throws Exception {
    return register("taro_dev", "たろう", "taro@example.com", "passw0rd123")
        .andExpect(status().isCreated())
        .andReturn();
  }

  private ResultActions refresh(String refreshToken) throws Exception {
    return mockMvc.perform(
        post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", refreshToken)));
  }

  private static final Pattern REFRESH_COOKIE = Pattern.compile("refresh_token=([^;]*)");

  private static String refreshCookieOf(MvcResult result) {
    String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(setCookie).isNotNull();
    Matcher m = REFRESH_COOKIE.matcher(setCookie);
    assertThat(m.find()).isTrue();
    return m.group(1);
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
