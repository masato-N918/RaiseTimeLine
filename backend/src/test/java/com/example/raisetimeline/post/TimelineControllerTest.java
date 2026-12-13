package com.example.raisetimeline.post;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.user.UserRepository;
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

/** タイムライン API の結合テスト（F06 の受け入れ条件のうち「すべて」タブ）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class TimelineControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;
  @Autowired EntityManagerFactory entityManagerFactory;

  PostApiTestSupport support;
  String taro;
  String hanako;

  @BeforeEach
  void setUp() {
    support = new PostApiTestSupport(mockMvc, userRepository, jwtService, jdbcTemplate);
    support.cleanUp();
    taro = support.userToken("taro_dev");
    hanako = support.userToken("hanako");
  }

  @Test
  void pagesThrough25PostsNewestFirst() throws Exception {
    List<Long> ids = createPosts(25);

    String first =
        timeline(taro, "")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(20)))
            .andExpect(jsonPath("$.items[0].id").value(ids.get(24)))
            .andExpect(jsonPath("$.items[19].id").value(ids.get(5)))
            .andExpect(jsonPath("$.nextCursor").value(ids.get(5).toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String cursor = JsonPath.read(first, "$.nextCursor");
    timeline(taro, "?cursor=" + cursor)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[0].id").value(ids.get(4)))
        .andExpect(jsonPath("$.items[4].id").value(ids.get(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void exactlyLimitPostsHasNoNextCursor() throws Exception {
    createPosts(3);

    timeline(taro, "?limit=3")
        .andExpect(jsonPath("$.items", hasSize(3)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void emptyTimeline() throws Exception {
    timeline(taro, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void showsAllUsersPostsWithIsMine() throws Exception {
    support.createPostId(taro, "たろうの投稿");
    support.createPostId(hanako, "はなこの投稿");

    timeline(taro, "")
        .andExpect(jsonPath("$.items[0].author.username").value("hanako"))
        .andExpect(jsonPath("$.items[0].isMine").value(false))
        .andExpect(jsonPath("$.items[1].author.username").value("taro_dev"))
        .andExpect(jsonPath("$.items[1].isMine").value(true));
  }

  @Test
  void excludesDeletedPosts() throws Exception {
    long kept = support.createPostId(taro, "残す");
    long deleted = support.createPostId(taro, "消す");
    mockMvc
        .perform(auth(delete("/api/v1/posts/" + deleted), taro))
        .andExpect(status().isNoContent());

    timeline(hanako, "")
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].id").value(kept));
  }

  @Test
  void rejectsInvalidParameters() throws Exception {
    for (String query :
        List.of(
            "?type=following",
            "?type=unknown",
            "?limit=0",
            "?limit=51",
            "?limit=abc",
            "?cursor=abc",
            "?cursor=0")) {
      timeline(taro, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc.perform(get("/api/v1/timeline")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/timeline/new-count?since=0")).andExpect(status().isUnauthorized());
  }

  @Test
  void issuesConstantNumberOfQueriesFor20Posts() throws Exception {
    createPosts(21);
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    timeline(taro, "").andExpect(jsonPath("$.items", hasSize(20)));

    // 投稿と投稿者は JOIN FETCH で 1 本。20 件分の SQL が発行されないこと（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(2);
  }

  // --- 新着件数 ---

  @Test
  void newCountCountsOthersActivePostsNewerThanSince() throws Exception {
    long since = support.createPostId(taro, "最後に取得したタイムラインの先頭");
    support.createPostId(hanako, "新着1");
    long deleted = support.createPostId(hanako, "新着2（削除）");
    support.createPostId(taro, "自分の投稿（数えない）");
    support.createPostId(hanako, "新着3");
    mockMvc.perform(auth(delete("/api/v1/posts/" + deleted), hanako));

    newCount(taro, "?since=" + since)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(2));
    // はなこから見ると、たろうの投稿だけが新着
    newCount(hanako, "?since=" + since).andExpect(jsonPath("$.count").value(1));
  }

  @Test
  void newCountDoesNotMissOthersPostsBeforeOwnPost() throws Exception {
    // 一覧の先頭が 10 のとき、はなこが 11、自分が 12 を投稿しても、11 は新着として数える
    long since = support.createPostId(hanako, "取得済みの先頭");
    support.createPostId(hanako, "見逃したくない投稿");
    support.createPostId(taro, "自分の投稿");

    newCount(taro, "?since=" + since).andExpect(jsonPath("$.count").value(1));
  }

  @Test
  void newCountIsCappedAt100() throws Exception {
    insertPostsDirectly(101);

    newCount(taro, "?since=0").andExpect(jsonPath("$.count").value(100));
  }

  @Test
  void newCountRejectsInvalidParameters() throws Exception {
    for (String query : List.of("", "?since=abc", "?since=-1", "?since=0&type=following")) {
      newCount(taro, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  private List<Long> createPosts(int count) throws Exception {
    List<Long> ids = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      ids.add(support.createPostId(i % 2 == 0 ? taro : hanako, "投稿" + i));
    }
    return ids;
  }

  private void insertPostsDirectly(int count) {
    Long userId =
        jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'hanako'", Long.class);
    jdbcTemplate.update(
        "INSERT INTO posts (user_id, content) SELECT ?, '投稿' || n FROM generate_series(1, ?) n",
        userId,
        count);
  }

  private ResultActions timeline(String token, String query) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/timeline" + query), token));
  }

  private ResultActions newCount(String token, String query) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/timeline/new-count" + query), token));
  }
}
