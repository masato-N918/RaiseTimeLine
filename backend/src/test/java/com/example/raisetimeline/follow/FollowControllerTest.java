package com.example.raisetimeline.follow;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** フォロー API の結合テスト（F10 の受け入れ条件のうち API で確かめられるもの）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class FollowControllerTest {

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

  // --- A60・A61 フォロー・解除 ---

  @Test
  void followsAndUnfollowsIdempotently() throws Exception {
    support
        .follow(taro, "hanako")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("hanako"))
        .andExpect(jsonPath("$.isFollowing").value(true))
        .andExpect(jsonPath("$.isFollowedBy").value(false))
        .andExpect(jsonPath("$.followerCount").value(1));
    // 2 回フォローしても件数は増えない
    support.follow(taro, "hanako").andExpect(jsonPath("$.followerCount").value(1));

    unfollow(taro, "hanako")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.isFollowing").value(false))
        .andExpect(jsonPath("$.followerCount").value(0));
    // フォローしていない相手への解除も成功する
    unfollow(taro, "hanako")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.followerCount").value(0));
  }

  @Test
  void reportsFollowedByAndCountsOtherFollowers() throws Exception {
    support.follow(hanako, "taro_dev");
    support.follow(support.userToken("jiro"), "hanako");

    support
        .follow(taro, "Hanako")
        .andExpect(jsonPath("$.username").value("hanako"))
        .andExpect(jsonPath("$.isFollowedBy").value(true))
        .andExpect(jsonPath("$.followerCount").value(2));
  }

  /** 受け入れ条件：自分自身をフォローしようとすると 400。 */
  @Test
  void cannotFollowSelf() throws Exception {
    support
        .follow(taro, "taro_dev")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CANNOT_FOLLOW_SELF"));
    unfollow(taro, "taro_dev").andExpect(status().isBadRequest());
  }

  @Test
  void dbRejectsSelfFollowByCheckConstraint() {
    long id = userId("taro_dev");
    assertThatThrownBy(() ->
            jdbcTemplate.update(
                "INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", id, id))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void unknownUserIs404() throws Exception {
    support
        .follow(taro, "nobody")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    unfollow(taro, "nobody").andExpect(status().isNotFound());
    list(taro, "nobody", "followers", "").andExpect(status().isNotFound());
    list(taro, "nobody", "following", "").andExpect(status().isNotFound());
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc.perform(put("/api/v1/users/hanako/follow")).andExpect(status().isUnauthorized());
    mockMvc.perform(delete("/api/v1/users/hanako/follow")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/users/hanako/following")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/users/hanako/followers")).andExpect(status().isUnauthorized());
  }

  // --- A62・A63 フォロー中一覧・フォロワー一覧 ---

  /** 受け入れ条件：フォロワー一覧の各行は「自分から見た」関係で、自分の行は isMe。 */
  @Test
  void followersShowRelationFromViewer() throws Exception {
    String jiro = support.userToken("jiro");
    support.follow(taro, "hanako");
    support.follow(jiro, "hanako");
    // jiro から見て：taro は jiro をフォローしている、jiro は taro をフォローしていない
    support.follow(taro, "jiro");

    list(jiro, "hanako", "followers", "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].username").value("jiro"))
        .andExpect(jsonPath("$.items[0].isMe").value(true))
        .andExpect(jsonPath("$.items[1].username").value("taro_dev"))
        .andExpect(jsonPath("$.items[1].isMe").value(false))
        .andExpect(jsonPath("$.items[1].isFollowing").value(false))
        .andExpect(jsonPath("$.items[1].isFollowedBy").value(true))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void followingListsFolloweesNewestFirst() throws Exception {
    support.userToken("jiro");
    support.follow(taro, "hanako");
    support.follow(taro, "jiro");

    list(hanako, "taro_dev", "following", "")
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].username").value("jiro"))
        .andExpect(jsonPath("$.items[1].username").value("hanako"))
        .andExpect(jsonPath("$.items[1].isMe").value(true));
    list(taro, "hanako", "following", "").andExpect(jsonPath("$.items", hasSize(0)));
  }

  @Test
  void pagesThroughFollowersWithSameCreatedAt() throws Exception {
    List<String> names = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      String name = "user" + i;
      names.add(name);
      support.follow(support.userToken(name), "hanako");
    }
    // 同じ日時のフォローがあっても、取りこぼし・重複がないこと
    jdbcTemplate.update("UPDATE follows SET created_at = '2026-12-01T00:00:00Z'");

    List<String> seen = new ArrayList<>();
    String cursor = null;
    do {
      String query = "?limit=2" + (cursor == null ? "" : "&cursor=" + cursor);
      String body =
          list(taro, "hanako", "followers", query)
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
    for (String kind : List.of("following", "followers")) {
      for (String query : List.of("?limit=0", "?limit=51", "?cursor=abc", "?cursor=!!!")) {
        list(taro, "hanako", kind, query)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
      }
    }
  }

  @Test
  void listIssuesConstantNumberOfQueries() throws Exception {
    for (int i = 0; i < 10; i++) {
      String token = support.userToken("user" + i);
      support.follow(token, "hanako");
      support.follow(taro, "user" + i);
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    list(taro, "hanako", "followers", "")
        .andExpect(jsonPath("$.items", hasSize(10)))
        .andExpect(jsonPath("$.items[0].isFollowing").value(true));

    // ① username から id ② フォロー＋ユーザ（JOIN FETCH）③ フォロー関係（IN 句でまとめて）の 3 本だけ（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
  }

  private long userId(String username) {
    return jdbcTemplate.queryForObject(
        "SELECT id FROM users WHERE username = ?", Long.class, username);
  }

  private ResultActions unfollow(String token, String username) throws Exception {
    return mockMvc.perform(auth(delete("/api/v1/users/" + username + "/follow"), token));
  }

  private ResultActions list(String token, String username, String kind, String query)
      throws Exception {
    return mockMvc.perform(auth(get("/api/v1/users/" + username + "/" + kind + query), token));
  }
}
