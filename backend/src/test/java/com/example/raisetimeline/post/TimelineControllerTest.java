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
            "?type=unknown",
            "?type=ALL",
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
  void showsLikeAndCommentCountsPerViewer() throws Exception {
    long postId = support.createPostId(taro, "いいね・コメントされる投稿");
    support.createPostId(taro, "反応のない投稿");
    support.like(hanako, postId);
    support.like(support.userToken("jiro"), postId);
    support.createCommentId(hanako, postId, "コメント1");
    long deleted = support.createCommentId(hanako, postId, "コメント2（削除）");
    mockMvc.perform(auth(delete("/api/v1/comments/" + deleted), hanako));

    timeline(hanako, "")
        .andExpect(jsonPath("$.items[0].likeCount").value(0))
        .andExpect(jsonPath("$.items[0].commentCount").value(0))
        .andExpect(jsonPath("$.items[0].likedByMe").value(false))
        .andExpect(jsonPath("$.items[1].id").value(postId))
        .andExpect(jsonPath("$.items[1].likeCount").value(2))
        .andExpect(jsonPath("$.items[1].commentCount").value(1))
        .andExpect(jsonPath("$.items[1].likedByMe").value(true));
    // いいね済みかどうかは見ている人ごとに変わる
    timeline(taro, "").andExpect(jsonPath("$.items[1].likedByMe").value(false));
  }

  @Test
  void issuesConstantNumberOfQueriesFor20Posts() throws Exception {
    List<Long> ids = createPosts(21);
    // 投稿ごとに、複数のユーザのいいね・コメントを付ける（件数を 1 件ずつ数えると SQL が増える状態にする）
    long taroId = userId("taro_dev");
    long hanakoId = userId("hanako");
    for (long id : ids) {
      jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", taroId, id);
      jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", hanakoId, id);
      jdbcTemplate.update(
          "INSERT INTO comments (post_id, user_id, content) VALUES (?, ?, 'c')", id, hanakoId);
      // 画像も 2 枚ずつ付ける（1 件ずつ読むと SQL が増える状態にする）
      for (int order = 0; order < 2; order++) {
        jdbcTemplate.update(
            "INSERT INTO post_images (post_id, s3_key, sort_order, width, height)"
                + " VALUES (?, ?, ?, 10, 10)",
            id,
            "posts/" + id + "/" + order + ".png",
            order);
      }
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    timeline(taro, "")
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.items[19].images", hasSize(2)))
        .andExpect(jsonPath("$.items[19].images[1].sortOrder").value(1))
        .andExpect(jsonPath("$.items[19].likeCount").value(2))
        .andExpect(jsonPath("$.items[19].commentCount").value(1))
        .andExpect(jsonPath("$.items[19].likedByMe").value(true));

    // ① 投稿＋投稿者（JOIN FETCH）② いいね数・コメント数・いいね済み（IN 句でまとめて 1 本）
    // ③ 画像（IN 句でまとめて 1 本）の 3 本だけ。20 件分の SQL が発行されないこと（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
  }

  // --- 「フォロー中」 ---

  /** 受け入れ条件：A をフォロー、B は未フォローなら、「フォロー中」には自分と A の投稿だけが出る。解除すると消える。 */
  @Test
  void followingShowsOwnAndFolloweesPostsOnly() throws Exception {
    String jiro = support.userToken("jiro");
    long mine = support.createPostId(taro, "自分の投稿");
    long followee = support.createPostId(hanako, "フォロー中の人の投稿");
    support.createPostId(jiro, "フォローしていない人の投稿");
    long deleted = support.createPostId(hanako, "削除した投稿");
    mockMvc.perform(auth(delete("/api/v1/posts/" + deleted), hanako));
    support.follow(taro, "hanako");

    timeline(taro, "?type=following")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].id").value(followee))
        .andExpect(jsonPath("$.items[1].id").value(mine));

    mockMvc.perform(auth(delete("/api/v1/users/hanako/follow"), taro));
    timeline(taro, "?type=following")
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].id").value(mine));
    // 「すべて」は変わらない
    timeline(taro, "").andExpect(jsonPath("$.items", hasSize(3)));
  }

  @Test
  void pagesThroughFollowingTimeline() throws Exception {
    support.follow(taro, "hanako");
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 25; i++) {
      ids.add(support.createPostId(hanako, "はなこ" + i));
      support.createPostId(support.userToken("other" + i), "他の人" + i);
    }

    String first =
        timeline(taro, "?type=following")
            .andExpect(jsonPath("$.items", hasSize(20)))
            .andExpect(jsonPath("$.items[0].id").value(ids.get(24)))
            .andExpect(jsonPath("$.nextCursor").value(ids.get(5).toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");
    timeline(taro, "?type=following&cursor=" + cursor)
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[4].id").value(ids.get(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void followingTimelineIssuesConstantNumberOfQueries() throws Exception {
    support.follow(taro, "hanako");
    for (int i = 0; i < 21; i++) {
      support.createPostId(hanako, "投稿" + i);
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    timeline(taro, "?type=following").andExpect(jsonPath("$.items", hasSize(20)));

    // ① 投稿＋投稿者（フォロー中はサブクエリで絞る）② 件数 ③ 画像（どちらも IN 句でまとめて）の 3 本だけ
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
  }

  @Test
  void newCountForFollowingCountsOnlyFollowees() throws Exception {
    String jiro = support.userToken("jiro");
    support.follow(taro, "hanako");
    long since = support.createPostId(taro, "取得済みの先頭");
    support.createPostId(hanako, "フォロー中の人の新着");
    support.createPostId(jiro, "フォローしていない人の新着");
    support.createPostId(taro, "自分の投稿（数えない）");

    newCount(taro, "?type=following&since=" + since)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.count").value(1));
    newCount(taro, "?since=" + since).andExpect(jsonPath("$.count").value(2));
    // 誰もフォローしていなければ 0
    newCount(jiro, "?type=following&since=" + since).andExpect(jsonPath("$.count").value(0));
  }

  private long userId(String username) {
    return jdbcTemplate.queryForObject(
        "SELECT id FROM users WHERE username = ?", Long.class, username);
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
    for (String query : List.of("", "?since=abc", "?since=-1", "?since=0&type=unknown")) {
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
