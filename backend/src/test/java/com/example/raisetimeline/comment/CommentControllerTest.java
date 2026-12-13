package com.example.raisetimeline.comment;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** コメント API の結合テスト（F08 の受け入れ条件）。 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CommentControllerTest {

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
    postId = support.createPostId(taro, "コメントされる投稿");
  }

  // --- 投稿 ---

  @Test
  void createdCommentAppearsInListAndCounts() throws Exception {
    support
        .createComment(hanako, postId, "  fetch join を使うと解決できますよ  ")
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", endsWith("/comments/" + lastCommentId())))
        .andExpect(jsonPath("$.comment.id").isNumber())
        .andExpect(jsonPath("$.comment.postId").value(postId))
        .andExpect(jsonPath("$.comment.content").value("fetch join を使うと解決できますよ"))
        .andExpect(jsonPath("$.comment.author.username").value("hanako"))
        .andExpect(jsonPath("$.comment.isMine").value(true))
        .andExpect(jsonPath("$.comment.createdAt").isString())
        .andExpect(jsonPath("$.commentCount").value(1));

    comments(taro, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(1)))
        .andExpect(jsonPath("$.items[0].content").value("fetch join を使うと解決できますよ"))
        .andExpect(jsonPath("$.items[0].isMine").value(false))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    mockMvc
        .perform(auth(get("/api/v1/timeline"), taro))
        .andExpect(jsonPath("$.items[0].commentCount").value(1));
  }

  @Test
  void canCommentOnOwnPost() throws Exception {
    support.createComment(taro, postId, "自分の投稿にも").andExpect(status().isCreated());
  }

  @Test
  void rejectsInvalidContent() throws Exception {
    for (String content : List.of("", "   ", "あ".repeat(281))) {
      support
          .createComment(hanako, postId, content)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
          .andExpect(jsonPath("$.details[0].field").value("content"));
    }
    mockMvc
        .perform(
            auth(post("/api/v1/posts/" + postId + "/comments"), hanako)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void cannotCommentOnDeletedPost() throws Exception {
    mockMvc
        .perform(auth(delete("/api/v1/posts/" + postId), taro))
        .andExpect(status().isNoContent());

    support
        .createComment(hanako, postId, "コメント")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
    comments(hanako, "").andExpect(status().isNotFound());
  }

  // --- 一覧 ---

  @Test
  void pagesThroughCommentsOldestFirst() throws Exception {
    List<Long> ids = new ArrayList<>();
    for (int i = 1; i <= 25; i++) {
      ids.add(support.createCommentId(i % 2 == 0 ? taro : hanako, postId, "コメント" + i));
    }

    String first =
        comments(taro, "")
            .andExpect(jsonPath("$.items", hasSize(20)))
            .andExpect(jsonPath("$.items[0].id").value(ids.get(0)))
            .andExpect(jsonPath("$.items[19].id").value(ids.get(19)))
            .andExpect(jsonPath("$.nextCursor").value(ids.get(19).toString()))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String cursor = JsonPath.read(first, "$.nextCursor");
    comments(taro, "?cursor=" + cursor)
        .andExpect(jsonPath("$.items", hasSize(5)))
        .andExpect(jsonPath("$.items[0].id").value(ids.get(20)))
        .andExpect(jsonPath("$.nextCursor").value(nullValue()));
  }

  @Test
  void rejectsInvalidParameters() throws Exception {
    for (String query : List.of("?limit=0", "?limit=51", "?cursor=abc", "?cursor=0")) {
      comments(taro, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void listIssuesConstantNumberOfQueries() throws Exception {
    for (int i = 0; i < 10; i++) {
      support.createCommentId(support.userToken("user" + i), postId, "コメント" + i);
    }
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.clear();

    comments(taro, "").andExpect(jsonPath("$.items", hasSize(10)));

    // 投稿の存在確認 1 本＋コメントとコメントした人（JOIN FETCH）1 本。人ごとに SQL が発行されないこと（NFR-12）
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
  }

  // --- 削除 ---

  @Test
  void deletesOwnComment() throws Exception {
    support.createCommentId(hanako, postId, "1");
    long mine = support.createCommentId(hanako, postId, "2");
    support.createCommentId(taro, postId, "3");

    deleteComment(hanako, mine)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.postId").value(postId))
        .andExpect(jsonPath("$.commentCount").value(2));

    comments(taro, "")
        .andExpect(jsonPath("$.items", hasSize(2)))
        .andExpect(jsonPath("$.items[*].content", org.hamcrest.Matchers.contains("1", "3")));
    mockMvc
        .perform(auth(get("/api/v1/posts/" + postId), taro))
        .andExpect(jsonPath("$.commentCount").value(2));
  }

  @Test
  void cannotDeleteOthersComment() throws Exception {
    long hanakos = support.createCommentId(hanako, postId, "はなこのコメント");

    // 投稿者であっても、他人のコメントは削除できない
    deleteComment(taro, hanakos)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    comments(taro, "").andExpect(jsonPath("$.items", hasSize(1)));
  }

  @Test
  void deletingMissingOrDeletedCommentIs404() throws Exception {
    long id = support.createCommentId(hanako, postId, "消す");
    deleteComment(hanako, id).andExpect(status().isOk());

    deleteComment(hanako, id)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
    deleteComment(hanako, 999_999).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
  }

  @Test
  void deletingCommentOfDeletedPostIs404() throws Exception {
    long id = support.createCommentId(hanako, postId, "コメント");
    mockMvc.perform(auth(delete("/api/v1/posts/" + postId), taro));

    deleteComment(hanako, id).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
  }

  @Test
  void requiresAuthentication() throws Exception {
    mockMvc
        .perform(get("/api/v1/posts/" + postId + "/comments"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post("/api/v1/posts/" + postId + "/comments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"a\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(delete("/api/v1/comments/1")).andExpect(status().isUnauthorized());
  }

  private ResultActions comments(String token, String query) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/posts/" + postId + "/comments" + query), token));
  }

  private ResultActions deleteComment(String token, long commentId) throws Exception {
    return mockMvc.perform(auth(delete("/api/v1/comments/" + commentId), token));
  }

  private long lastCommentId() {
    return jdbcTemplate.queryForObject("SELECT max(id) FROM comments", Long.class);
  }
}
