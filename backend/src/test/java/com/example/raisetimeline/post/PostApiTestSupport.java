package com.example.raisetimeline.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** 投稿 API の結合テストで使う、ユーザの作成とトークンの発行。 */
final class PostApiTestSupport {

  private final MockMvc mockMvc;
  private final UserRepository userRepository;
  private final JwtService jwtService;
  private final JdbcTemplate jdbcTemplate;

  PostApiTestSupport(
      MockMvc mockMvc,
      UserRepository userRepository,
      JwtService jwtService,
      JdbcTemplate jdbcTemplate) {
    this.mockMvc = mockMvc;
    this.userRepository = userRepository;
    this.jwtService = jwtService;
    this.jdbcTemplate = jdbcTemplate;
  }

  void cleanUp() {
    jdbcTemplate.update("DELETE FROM posts");
    jdbcTemplate.update("DELETE FROM refresh_tokens");
    jdbcTemplate.update("DELETE FROM users");
  }

  /** ユーザを作り、そのユーザのアクセストークンを返す。 */
  String userToken(String username) {
    User user =
        userRepository.save(
            new User(username, username + " さん", username + "@example.com", "unused-hash"));
    return jwtService.issue(user.getId());
  }

  ResultActions createPost(String token, String content) throws Exception {
    return mockMvc.perform(auth(multipart("/api/v1/posts").param("content", content), token));
  }

  long createPostId(String token, String content) throws Exception {
    String body = createPost(token, content).andReturn().getResponse().getContentAsString();
    return ((Number) JsonPath.read(body, "$.id")).longValue();
  }

  static <B extends AbstractMockHttpServletRequestBuilder<B>> B auth(B request, String token) {
    return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
  }
}
