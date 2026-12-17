package com.example.raisetimeline.user;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.post.PostApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** プロフィール API の結合テスト（F09 の受け入れ条件のうち、アイコンとフォロー以外）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class UserControllerTest {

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

  // --- A50 プロフィール ---

  @Test
  void showsOthersProfile() throws Exception {
    profile(taro, "hanako")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("hanako"))
        .andExpect(jsonPath("$.displayName").value("hanako さん"))
        .andExpect(jsonPath("$.bio").value(""))
        .andExpect(jsonPath("$.avatarUrl").value(nullValue()))
        .andExpect(jsonPath("$.createdAt").isNotEmpty())
        .andExpect(jsonPath("$.postCount").value(0))
        .andExpect(jsonPath("$.followingCount").value(0))
        .andExpect(jsonPath("$.followerCount").value(0))
        .andExpect(jsonPath("$.isMe").value(false))
        .andExpect(jsonPath("$.isFollowing").value(false))
        .andExpect(jsonPath("$.isFollowedBy").value(false));
  }

  @Test
  void showsFollowCountsAndRelation() throws Exception {
    String jiro = support.userToken("jiro");
    support.follow(taro, "hanako");
    support.follow(jiro, "hanako");
    support.follow(hanako, "taro_dev");

    profile(taro, "hanako")
        .andExpect(jsonPath("$.followingCount").value(1))
        .andExpect(jsonPath("$.followerCount").value(2))
        .andExpect(jsonPath("$.isFollowing").value(true))
        .andExpect(jsonPath("$.isFollowedBy").value(true));
    // jiro から見ると、はなこはフォロー中だが、はなこからはフォローされていない
    profile(jiro, "hanako")
        .andExpect(jsonPath("$.isFollowing").value(true))
        .andExpect(jsonPath("$.isFollowedBy").value(false));
    profile(taro, "taro_dev")
        .andExpect(jsonPath("$.followingCount").value(1))
        .andExpect(jsonPath("$.followerCount").value(1));
  }

  @Test
  void showsOwnProfileWithIsMe() throws Exception {
    profile(taro, "taro_dev").andExpect(jsonPath("$.isMe").value(true));
  }

  @Test
  void findsUsernameCaseInsensitively() throws Exception {
    profile(taro, "Hanako")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("hanako"));
  }

  @Test
  void unknownUserIs404() throws Exception {
    profile(taro, "nobody")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    userPosts(taro, "nobody", "")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc.perform(get("/api/v1/users/hanako")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/users/hanako/posts")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            patch("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"x\"}"))
        .andExpect(status().isUnauthorized());
  }

  /** 受け入れ条件：投稿 3 件（うち 1 件削除済み）なら、投稿数 2 と 2 件の投稿が表示される。 */
  @Test
  void postCountAndListExcludeDeletedPosts() throws Exception {
    long first = support.createPostId(hanako, "1件目");
    long deleted = support.createPostId(hanako, "2件目（削除）");
    long third = support.createPostId(hanako, "3件目");
    support.createPostId(taro, "他の人の投稿");
    mockMvc
        .perform(auth(delete("/api/v1/posts/" + deleted), hanako))
        .andExpect(status().isNoContent());

    profile(taro, "hanako").andExpect(jsonPath("$.postCount").value(2));
    userPosts(taro, "hanako", "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[0].id").value(third))
        .andExpect(jsonPath("$.items[0].isMine").value(false))
        .andExpect(jsonPath("$.items[1].id").value(first))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  // --- A51 ユーザの投稿一覧 ---

  @Test
  void pagesThroughUsersPostsNewestFirst() throws Exception {
    List<Long> ids = new ArrayList<>();
    for (int i = 1; i <= 25; i++) {
      ids.add(support.createPostId(hanako, "投稿" + i));
      // 他のユーザの投稿が間に入っても、一覧には出ない
      support.createPostId(taro, "たろう" + i);
    }

    String first =
        userPosts(taro, "hanako", "")
            .andExpect(jsonPath("$.items", hasSize(20)))
            .andExpect(jsonPath("$.items[0].id").value(ids.get(24)))
            .andExpect(jsonPath("$.items[19].id").value(ids.get(5)))
            .andExpect(jsonPath("$.nextCursor").value(ids.get(5).toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String cursor = JsonPath.read(first, "$.nextCursor");
    userPosts(taro, "hanako", "?cursor=" + cursor)
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[0].id").value(ids.get(4)))
        .andExpect(jsonPath("$.items[4].id").value(ids.get(0)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void userPostsRejectInvalidParameters() throws Exception {
    for (String query :
        List.of("?limit=0", "?limit=51", "?limit=abc", "?cursor=abc", "?cursor=0")) {
      userPosts(taro, "hanako", query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void userPostsIssueConstantNumberOfQueries() throws Exception {
    long hanakoId =
        jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'hanako'", Long.class);
    for (int i = 0; i < 21; i++) {
      long id = support.createPostId(hanako, "投稿" + i);
      jdbcTemplate.update("INSERT INTO likes (user_id, post_id) VALUES (?, ?)", hanakoId, id);
      jdbcTemplate.update(
          "INSERT INTO comments (post_id, user_id, content) VALUES (?, ?, 'c')", id, hanakoId);
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    userPosts(taro, "hanako", "")
        .andExpect(jsonPath("$.items", hasSize(20)))
        .andExpect(jsonPath("$.items[19].likeCount").value(1))
        .andExpect(jsonPath("$.items[19].commentCount").value(1));

    // ① ユーザ（username から id）② 投稿＋投稿者（JOIN FETCH）③ 件数 ④ 画像（どちらも IN 句でまとめて 1 本）の 4 本だけ
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
  }

  // --- A52 プロフィール編集 ---

  /** 受け入れ条件：表示名・自己紹介を変えると、プロフィールとタイムラインの自分の投稿に反映される。 */
  @Test
  void updatesOwnProfileAndReflectsInTimeline() throws Exception {
    long postId = support.createPostId(taro, "自分の投稿");

    updateMe(taro, "  たろう🌸  ", "Java と React を\r\n\r\n\r\n勉強中です  ")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("taro_dev"))
        .andExpect(jsonPath("$.displayName").value("たろう🌸"))
        .andExpect(jsonPath("$.bio").value("Java と React を\n\n勉強中です"))
        .andExpect(jsonPath("$.postCount").value(1))
        .andExpect(jsonPath("$.isMe").value(true));

    profile(hanako, "taro_dev")
        .andExpect(jsonPath("$.displayName").value("たろう🌸"))
        .andExpect(jsonPath("$.bio").value("Java と React を\n\n勉強中です"));
    mockMvc
        .perform(auth(get("/api/v1/timeline"), hanako))
        .andExpect(jsonPath("$.items[0].id").value(postId))
        .andExpect(jsonPath("$.items[0].author.displayName").value("たろう🌸"));
    mockMvc
        .perform(auth(get("/api/v1/auth/me"), taro))
        .andExpect(jsonPath("$.displayName").value("たろう🌸"));
  }

  @Test
  void omittedBioBecomesEmpty() throws Exception {
    updateMe(taro, "たろう", "自己紹介").andExpect(status().isOk());

    updateMe(taro, "たろう", null).andExpect(status().isOk()).andExpect(jsonPath("$.bio").value(""));
  }

  @Test
  void acceptsBoundaryLengthsCountingEmojiAsOneChar() throws Exception {
    updateMe(taro, "あ".repeat(50), "😀".repeat(160))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bio").value("😀".repeat(160)));
  }

  @Test
  void rejectsInvalidProfile() throws Exception {
    updateMe(taro, "   ", "ok")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.details[0].field").value("displayName"))
        .andExpect(jsonPath("$.details[0].message").value("表示名は1〜50文字で入力してください"));
    updateMe(taro, null, "ok")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("displayName"));
    updateMe(taro, "あ".repeat(51), "ok")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("displayName"));
    updateMe(taro, "たろう", "あ".repeat(161))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("bio"))
        .andExpect(jsonPath("$.details[0].message").value("自己紹介は160文字以内で入力してください"));

    // 失敗したら何も変わらない
    profile(taro, "taro_dev").andExpect(jsonPath("$.displayName").value("taro_dev さん"));
  }

  @Test
  void cannotChangeUsernameOrOthersProfile() throws Exception {
    // username・email は受け付けない（無視する）。他人を指定する口もない
    mockMvc
        .perform(
            auth(patch("/api/v1/users/me"), taro)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"displayName\":\"たろう\",\"username\":\"hanako\",\"email\":\"x@example.com\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("taro_dev"));
    profile(taro, "hanako").andExpect(jsonPath("$.displayName").value("hanako さん"));
    mockMvc
        .perform(
            auth(patch("/api/v1/users/hanako"), taro)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"のっとり\"}"))
        .andExpect(status().is4xxClientError());
    profile(taro, "hanako").andExpect(jsonPath("$.displayName").value("hanako さん"));
  }

  private ResultActions profile(String token, String username) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/users/" + username), token));
  }

  private ResultActions userPosts(String token, String username, String query) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/users/" + username + "/posts" + query), token));
  }

  private ResultActions updateMe(String token, String displayName, String bio) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("displayName", displayName);
    body.put("bio", bio);
    return mockMvc.perform(
        auth(patch("/api/v1/users/me"), token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JsonPath.parse(body).jsonString()));
  }
}
