package com.example.raisetimeline.user;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.post.PostApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** ユーザ検索 API（A55）の結合テスト（F12 の受け入れ条件のうち API で確かめられるもの）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class UserSearchControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;
  @Autowired EntityManagerFactory entityManagerFactory;

  PostApiTestSupport support;
  String taro;

  @BeforeEach
  void setUp() {
    support = new PostApiTestSupport(mockMvc, userRepository, jwtService, jdbcTemplate);
    support.cleanUp();
    taro = support.userToken("taro");
    support.userToken("hanako");
    setDisplayName("hanako", "はなこ");
  }

  /** 受け入れ条件：「hana」「HANA」「@hanako」「はな」のどれでもはなこさんが出る（大文字小文字を区別しない部分一致）。 */
  @Test
  void findsByUsernameOrDisplayNameIgnoringCase() throws Exception {
    for (String q : List.of("hana", "HANA", "@hanako", " @hanako ", "はな", "ana")) {
      search(taro, q)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.items", hasSize(1)))
          .andExpect(jsonPath("$.items[0].username").value("hanako"))
          .andExpect(jsonPath("$.items[0].displayName").value("はなこ"))
          .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }
  }

  @Test
  void returnsEmptyItemsWhenNothingMatches() throws Exception {
    search(taro, "nobody")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  /** 受け入れ条件：username の完全一致 → 前方一致 → その他の部分一致の順。同じ順位は username の昇順。 */
  @Test
  void ordersExactThenPrefixThenOthers() throws Exception {
    support.userToken("jiro_dev");
    support.userToken("a_jiro");
    support.userToken("jiro");
    support.userToken("jiroo");
    support.userToken("saburo");
    setDisplayName("saburo", "じろう jiro の弟");

    search(taro, "jiro")
        .andExpect(
            jsonPath("$.items[*].username")
                .value(contains("jiro", "jiro_dev", "jiroo", "a_jiro", "saburo")));
  }

  /** 受け入れ条件：「%」「_」「\」はワイルドカードではなく文字として扱う（全件ヒットにしない）。 */
  @Test
  void escapesLikeWildcards() throws Exception {
    support.userToken("jiro");
    search(taro, "%").andExpect(jsonPath("$.items", hasSize(0)));
    search(taro, "\\").andExpect(jsonPath("$.items", hasSize(0)));
    // "_" は username に使える文字なので、"_" を含むユーザだけが出る
    support.userToken("ji_ro");
    search(taro, "_").andExpect(jsonPath("$.items[*].username").value(contains("ji_ro")));
    // 表示名の "%" は文字として一致する
    setDisplayName("jiro", "100% じろう");
    search(taro, "0%").andExpect(jsonPath("$.items[*].username").value(contains("jiro")));
  }

  /** 受け入れ条件：自分も結果に含め isMe=true。各行のフォロー関係は自分から見た値。 */
  @Test
  void includesSelfAndRelationsFromViewer() throws Exception {
    String hanako = jwtService.issue(userId("hanako"));
    support.follow(taro, "hanako");
    support.follow(hanako, "taro");

    search(taro, "a")
        .andExpect(jsonPath("$.items[*].username").value(contains("hanako", "taro")))
        .andExpect(jsonPath("$.items[0].isMe").value(false))
        .andExpect(jsonPath("$.items[0].isFollowing").value(true))
        .andExpect(jsonPath("$.items[0].isFollowedBy").value(true))
        .andExpect(jsonPath("$.items[1].isMe").value(true))
        .andExpect(jsonPath("$.items[1].isFollowing").value(false));
  }

  /** 受け入れ条件：21 人以上一致したら続きをカーソルで読める。順位をまたいでも重複・取りこぼしがない。 */
  @Test
  void pagesWithCursorAcrossRanks() throws Exception {
    List<String> expected = new ArrayList<>();
    expected.add("user");
    support.userToken("user");
    for (int i = 0; i < 12; i++) {
      String name = "user%02d".formatted(i);
      support.userToken(name);
      expected.add(name);
    }
    for (int i = 0; i < 12; i++) {
      String name = "a_user%02d".formatted(i);
      support.userToken(name);
      expected.add(name);
    }

    List<String> actual = new ArrayList<>();
    String cursor = null;
    int pages = 0;
    do {
      String query = "?q=user&limit=10" + (cursor == null ? "" : "&cursor=" + cursor);
      String body =
          mockMvc
              .perform(auth(get("/api/v1/users" + query), taro))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      actual.addAll(JsonPath.read(body, "$.items[*].username"));
      cursor = JsonPath.read(body, "$.nextCursor");
      pages++;
    } while (cursor != null);

    assertThat(actual).containsExactlyElementsOf(expected);
    assertThat(pages).isEqualTo(3);
  }

  @Test
  void defaultLimitIs20() throws Exception {
    for (int i = 0; i < 21; i++) {
      support.userToken("user%02d".formatted(i));
    }
    mockMvc
        .perform(auth(get("/api/v1/users?q=user"), taro))
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.nextCursor").isString());
  }

  /** キーワードは前後の空白と先頭の @ を除いて 1〜50 文字。cursor・limit が不正なら 400。 */
  @Test
  void rejectsInvalidParameters() throws Exception {
    for (String q : List.of("", "   ", "@", "あ".repeat(51))) {
      search(taro, q)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
          .andExpect(jsonPath("$.details[0].field").value("q"));
    }
    // 50 文字（コードポイント単位。絵文字も 1 文字）は通る
    search(taro, "😀".repeat(50)).andExpect(status().isOk());
    mockMvc
        .perform(auth(get("/api/v1/users"), taro))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    for (String query :
        List.of("cursor=!!!", "cursor=Zm9v", "cursor=OV9mb28", "limit=0", "limit=51")) {
      mockMvc
          .perform(auth(get("/api/v1/users?q=hana&" + query), taro))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc.perform(get("/api/v1/users?q=hana")).andExpect(status().isUnauthorized());
  }

  @Test
  void issuesConstantNumberOfQueries() throws Exception {
    for (int i = 0; i < 10; i++) {
      String token = support.userToken("user" + i);
      support.follow(token, "taro");
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    search(taro, "user").andExpect(jsonPath("$.items", hasSize(10)));

    // ① 検索 ② フォロー関係（IN 句でまとめて）の 2 本だけ（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
  }

  private ResultActions search(String token, String q) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/users").param("q", q), token));
  }

  private void setDisplayName(String username, String displayName) {
    jdbcTemplate.update(
        "UPDATE users SET display_name = ? WHERE username = ?", displayName, username);
  }

  private long userId(String username) {
    return jdbcTemplate.queryForObject(
        "SELECT id FROM users WHERE username = ?", Long.class, username);
  }
}
