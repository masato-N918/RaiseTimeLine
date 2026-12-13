package com.example.raisetimeline.post;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.user.UserRepository;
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

/** 投稿 API の結合テスト（F03・F05 の受け入れ条件）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class PostControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;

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

  // --- F03 投稿 ---

  @Test
  void createReturnsPostWithZeroCounts() throws Exception {
    support
        .createPost(taro, "こんにちは")
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", endsWith("/api/v1/posts/" + lastPostId())))
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.content").value("こんにちは"))
        .andExpect(jsonPath("$.images").isEmpty())
        .andExpect(jsonPath("$.author.username").value("taro_dev"))
        .andExpect(jsonPath("$.author.displayName").value("taro_dev さん"))
        .andExpect(jsonPath("$.likeCount").value(0))
        .andExpect(jsonPath("$.commentCount").value(0))
        .andExpect(jsonPath("$.likedByMe").value(false))
        .andExpect(jsonPath("$.isMine").value(true))
        .andExpect(jsonPath("$.createdAt").isString())
        .andExpect(jsonPath("$.editedAt").value(nullValue()));
  }

  @Test
  void createAccepts280CharactersAndRejects281() throws Exception {
    support.createPost(taro, "あ".repeat(280)).andExpect(status().isCreated());
    support
        .createPost(taro, "あ".repeat(281))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.details[0].field").value("content"))
        .andExpect(jsonPath("$.details[0].message").value("280文字以内で入力してください"));
  }

  @Test
  void createRejectsMissingOrBlankContent() throws Exception {
    mockMvc
        .perform(auth(multipart("/api/v1/posts"), taro))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].message").value("本文か画像を入力してください"));
    support.createPost(taro, "  \n  ").andExpect(status().isBadRequest());
  }

  @Test
  void createStoresScriptAsPlainText() throws Exception {
    long id = support.createPostId(taro, "<script>alert(1)</script>");

    getPost(taro, id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").value("<script>alert(1)</script>"));
  }

  @Test
  void createRequiresAuthentication() throws Exception {
    mockMvc
        .perform(multipart("/api/v1/posts").param("content", "こんにちは"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void getShowsIsMineOnlyToAuthor() throws Exception {
    long id = support.createPostId(taro, "こんにちは");

    getPost(taro, id).andExpect(jsonPath("$.isMine").value(true));
    getPost(hanako, id).andExpect(status().isOk()).andExpect(jsonPath("$.isMine").value(false));
  }

  @Test
  void getUnknownPostReturns404() throws Exception {
    getPost(taro, 999_999)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
  }

  @Test
  void getWithNonNumericIdReturns400() throws Exception {
    mockMvc
        .perform(auth(get("/api/v1/posts/abc"), taro))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  // --- F05 編集・削除 ---

  @Test
  void updateOwnPostSetsEditedAt() throws Exception {
    long id = support.createPostId(taro, "誤字あり");

    updatePost(taro, id, "{\"content\":\"誤字なし\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").value("誤字なし"))
        .andExpect(jsonPath("$.editedAt").isString());
    getPost(hanako, id).andExpect(jsonPath("$.content").value("誤字なし"));
  }

  @Test
  void updateOthersPostReturns403AndKeepsContent() throws Exception {
    long id = support.createPostId(taro, "元の本文");

    updatePost(hanako, id, "{\"content\":\"書き換え\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    getPost(taro, id)
        .andExpect(jsonPath("$.content").value("元の本文"))
        .andExpect(jsonPath("$.editedAt").value(nullValue()));
  }

  @Test
  void updateValidatesContent() throws Exception {
    long id = support.createPostId(taro, "元の本文");

    updatePost(taro, id, "{\"content\":\"" + "あ".repeat(281) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details[0].field").value("content"));
    updatePost(taro, id, "{\"content\":\"   \"}").andExpect(status().isBadRequest());
  }

  @Test
  void deleteOthersPostReturns403AndKeepsPost() throws Exception {
    long id = support.createPostId(taro, "消されたくない");

    mockMvc
        .perform(auth(delete("/api/v1/posts/" + id), hanako))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    getPost(taro, id).andExpect(status().isOk());
  }

  @Test
  void deleteOwnPostHidesIt() throws Exception {
    long id = support.createPostId(taro, "間違えた");

    mockMvc.perform(auth(delete("/api/v1/posts/" + id), taro)).andExpect(status().isNoContent());

    getPost(taro, id).andExpect(status().isNotFound());
    updatePost(taro, id, "{\"content\":\"復活\"}").andExpect(status().isNotFound());
    mockMvc.perform(auth(delete("/api/v1/posts/" + id), taro)).andExpect(status().isNotFound());
    // 論理削除なので行は残る
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NOT NULL FROM posts WHERE id = ?", Boolean.class, id))
        .isTrue();
  }

  private ResultActions getPost(String token, long id) throws Exception {
    return mockMvc.perform(auth(get("/api/v1/posts/" + id), token));
  }

  private ResultActions updatePost(String token, long id, String json) throws Exception {
    return mockMvc.perform(
        auth(patch("/api/v1/posts/" + id), token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
  }

  private long lastPostId() {
    Long id = jdbcTemplate.queryForObject("SELECT max(id) FROM posts", Long.class);
    return id == null ? -1 : id;
  }
}
