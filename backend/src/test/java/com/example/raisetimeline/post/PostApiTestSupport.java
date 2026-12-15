package com.example.raisetimeline.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** 投稿・いいね・コメント API の結合テストで使う、ユーザの作成とトークンの発行、投稿などの作成。 */
public final class PostApiTestSupport {

  private final MockMvc mockMvc;
  private final UserRepository userRepository;
  private final JwtService jwtService;
  private final JdbcTemplate jdbcTemplate;

  public PostApiTestSupport(
      MockMvc mockMvc,
      UserRepository userRepository,
      JwtService jwtService,
      JdbcTemplate jdbcTemplate) {
    this.mockMvc = mockMvc;
    this.userRepository = userRepository;
    this.jwtService = jwtService;
    this.jdbcTemplate = jdbcTemplate;
  }

  public void cleanUp() {
    jdbcTemplate.update("DELETE FROM follows");
    jdbcTemplate.update("DELETE FROM comments");
    jdbcTemplate.update("DELETE FROM likes");
    jdbcTemplate.update("DELETE FROM posts");
    jdbcTemplate.update("DELETE FROM refresh_tokens");
    jdbcTemplate.update("DELETE FROM users");
  }

  /** ユーザを作り、そのユーザのアクセストークンを返す。 */
  public String userToken(String username) {
    User user =
        userRepository.save(
            new User(username, username + " さん", username + "@example.com", "unused-hash"));
    return jwtService.issue(user.getId());
  }

  public ResultActions createPost(String token, String content) throws Exception {
    return mockMvc.perform(auth(multipart("/api/v1/posts").param("content", content), token));
  }

  public long createPostId(String token, String content) throws Exception {
    String body = createPost(token, content).andReturn().getResponse().getContentAsString();
    return ((Number) JsonPath.read(body, "$.id")).longValue();
  }

  public static <B extends AbstractMockHttpServletRequestBuilder<B>> B auth(
      B request, String token) {
    return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
  }

  /** いいねする（PUT /posts/{postId}/likes/me）。 */
  public ResultActions like(String token, long postId) throws Exception {
    return mockMvc.perform(auth(put("/api/v1/posts/" + postId + "/likes/me"), token));
  }

  /** フォローする（PUT /users/{username}/follow）。 */
  public ResultActions follow(String token, String username) throws Exception {
    return mockMvc.perform(auth(put("/api/v1/users/" + username + "/follow"), token));
  }

  /** コメントする（POST /posts/{postId}/comments）。 */
  public ResultActions createComment(String token, long postId, String content) throws Exception {
    return mockMvc.perform(
        auth(post("/api/v1/posts/" + postId + "/comments"), token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JsonPath.parse(Map.of("content", content)).jsonString()));
  }

  public long createCommentId(String token, long postId, String content) throws Exception {
    String body =
        createComment(token, postId, content).andReturn().getResponse().getContentAsString();
    return ((Number) JsonPath.read(body, "$.comment.id")).longValue();
  }
}
