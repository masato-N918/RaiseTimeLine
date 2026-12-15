package com.example.raisetimeline.like;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.post.PostApiTestSupport;
import com.example.raisetimeline.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

/** いいね API の結合テスト（F07 の受け入れ条件）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class LikeControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;
  @Autowired EntityManagerFactory entityManagerFactory;

  PostApiTestSupport support;
  String taro;
  String hanako;
  long postId;

  @BeforeEach
  void setUp() throws Exception {
    support = new PostApiTestSupport(mockMvc, userRepository, jwtService, jdbcTemplate);
    support.cleanUp();
    taro = support.userToken("taro_dev");
    hanako = support.userToken("hanako");
    postId = support.createPostId(taro, "いいねされる投稿");
  }

  // --- いいね・取り消し ---

  @Test
  void likeThenUnlike() throws Exception {
    support
        .like(hanako, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.postId").value(postId))
        .andExpect(jsonPath("$.likeCount").value(1))
        .andExpect(jsonPath("$.likedByMe").value(true));
    post(hanako).andExpect(jsonPath("$.likeCount").value(1));
    post(hanako).andExpect(jsonPath("$.likedByMe").value(true));

    unlike(hanako, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(0))
        .andExpect(jsonPath("$.likedByMe").value(false));
    post(hanako).andExpect(jsonPath("$.likeCount").value(0));
  }

  @Test
  void canLikeOwnPost() throws Exception {
    support
        .like(taro, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1));
  }

  @Test
  void likeAndUnlikeAreIdempotent() throws Exception {
    support.like(hanako, postId);
    support
        .like(hanako, postId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likeCount").value(1));

    unlike(hanako, postId);
    unlike(hanako, postId).andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(0));
    // いいねしていない投稿の取り消しも成功する
    unlike(taro, postId).andExpect(status().isOk()).andExpect(jsonPath("$.likeCount").value(0));
  }

  @Test
  void concurrentLikesCreateOnlyOneRow() throws Exception {
    int threads = 8;
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Integer>> results = new ArrayList<>();
    try {
      for (int i = 0; i < threads; i++) {
        Callable<Integer> task =
            () -> {
              start.await();
              return support.like(hanako, postId).andReturn().getResponse().getStatus();
            };
        results.add(executor.submit(task));
      }
      start.countDown();
      for (Future<Integer> result : results) {
        assertThat(result.get()).isEqualTo(200);
      }
    } finally {
      executor.shutdownNow();
    }

    Integer rows =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM likes WHERE post_id = ?", Integer.class, postId);
    assertThat(rows).isEqualTo(1);
  }

  @Test
  void cannotLikeDeletedOrMissingPost() throws Exception {
    mockMvc
        .perform(auth(delete("/api/v1/posts/" + postId), taro))
        .andExpect(status().isNoContent());

    support
        .like(hanako, postId)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    unlike(hanako, postId).andExpect(status().isNotFound());
    likers(hanako, postId, "").andExpect(status().isNotFound());
    support.like(hanako, 999_999).andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
  }

  @Test
  void requiresAuthentication() throws Exception {
    String path = "/api/v1/posts/" + postId + "/likes";
    mockMvc.perform(put(path + "/me")).andExpect(status().isUnauthorized());
    mockMvc.perform(delete(path + "/me")).andExpect(status().isUnauthorized());
    mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
  }

  // --- いいねしたユーザ一覧 ---

  @Test
  void listsLikersNewestFirst() throws Exception {
    String jiro = support.userToken("jiro");
    support.like(hanako, postId);
    support.like(jiro, postId);
    support.like(taro, postId);

    likers(jiro, postId, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(3)))
        .andExpect(jsonPath("$.items[0].username").value("taro_dev"))
        .andExpect(jsonPath("$.items[0].displayName").value("taro_dev さん"))
        .andExpect(jsonPath("$.items[0].bio").value(""))
        .andExpect(jsonPath("$.items[0].isMe").value(false))
        .andExpect(jsonPath("$.items[0].isFollowing").value(false))
        .andExpect(jsonPath("$.items[0].isFollowedBy").value(false))
        .andExpect(jsonPath("$.items[1].username").value("jiro"))
        .andExpect(jsonPath("$.items[1].isMe").value(true))
        .andExpect(jsonPath("$.items[2].username").value("hanako"))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void likersShowFollowStateFromViewer() throws Exception {
    String jiro = support.userToken("jiro");
    support.like(hanako, postId);
    support.like(jiro, postId);
    // taro は hanako をフォロー、jiro は taro をフォロー
    support.follow(taro, "hanako");
    support.follow(jiro, "taro_dev");

    likers(taro, postId, "")
        .andExpect(jsonPath("$.items[0].username").value("jiro"))
        .andExpect(jsonPath("$.items[0].isFollowing").value(false))
        .andExpect(jsonPath("$.items[0].isFollowedBy").value(true))
        .andExpect(jsonPath("$.items[1].username").value("hanako"))
        .andExpect(jsonPath("$.items[1].isFollowing").value(true))
        .andExpect(jsonPath("$.items[1].isFollowedBy").value(false));
  }

  @Test
  void pagesThroughLikersWithCursor() throws Exception {
    List<String> names = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      String name = "user" + i;
      names.add(name);
      support.like(support.userToken(name), postId);
    }
    // 同じ日時のいいねがあっても、取りこぼし・重複がないこと
    jdbcTemplate.update("UPDATE likes SET created_at = '2026-12-01T00:00:00Z'");

    List<String> seen = new ArrayList<>();
    String cursor = null;
    do {
      String query = "?limit=2" + (cursor == null ? "" : "&cursor=" + cursor);
      String body =
          likers(taro, postId, query)
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      List<String> usernames = JsonPath.read(body, "$.items[*].username");
      seen.addAll(usernames);
      cursor = JsonPath.read(body, "$.nextCursor");
    } while (cursor != null);

    assertThat(seen).containsExactlyInAnyOrderElementsOf(names).doesNotHaveDuplicates();
  }

  @Test
  void rejectsInvalidParameters() throws Exception {
    for (String query : List.of("?limit=0", "?limit=51", "?cursor=abc", "?cursor=!!!")) {
      likers(taro, postId, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void likersListIssuesConstantNumberOfQueries() throws Exception {
    for (int i = 0; i < 10; i++) {
      support.like(support.userToken("user" + i), postId);
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    likers(taro, postId, "").andExpect(jsonPath("$.items", hasSize(10)));

    // 投稿の存在確認 1 本＋いいねとユーザ（JOIN FETCH）1 本＋フォロー関係（IN 句でまとめて）1 本。
    // ユーザごとに SQL が発行されないこと（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
  }

  private ResultActions unlike(String token, long id) throws Exception {
    return mockMvc.perform(auth(delete("/api/v1/posts/" + id + "/likes/me"), token));
  }

  private ResultActions likers(String token, long id, String query) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/posts/" + id + "/likes" + query), token));
  }

  private ResultActions post(String token) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/posts/" + postId), token));
  }
}
