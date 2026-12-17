package com.example.raisetimeline.user;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.image.TestImages;
import com.example.raisetimeline.post.PostApiTestSupport;
import com.example.raisetimeline.storage.InMemoryImageStorage;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** アイコンの変更・削除 API（A53・A54）の結合テスト（F09 の受け入れ条件のうちアイコン）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class AvatarControllerTest {

  static final String AVATAR_URL =
      "^" + InMemoryImageStorage.BASE_URL + "/avatars/\\d+/[0-9a-f-]{36}\\.%s$";

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;
  @Autowired InMemoryImageStorage storage;

  PostApiTestSupport support;
  String taro;
  String hanako;

  @BeforeEach
  void setUp() {
    support = new PostApiTestSupport(mockMvc, userRepository, jwtService, jdbcTemplate);
    support.cleanUp();
    storage.clear();
    taro = support.userToken("taro_dev");
    hanako = support.userToken("hanako");
  }

  @Test
  void changesAvatarAndShowsItEverywhere() throws Exception {
    String url = avatarUrl(upload(taro, file("me.jpg", TestImages.jpeg(8, 8))));
    assertThat(url).matches(AVATAR_URL.formatted("jpg"));
    String key = url.substring(InMemoryImageStorage.BASE_URL.length() + 1);
    assertThat(storage.keys()).containsExactly(key);
    assertThat(storage.get(key).contentType()).isEqualTo("image/jpeg");

    // 自分（me）・プロフィール・タイムラインの投稿者・コメントした人に反映される
    mockMvc
        .perform(auth(get("/api/v1/auth/me"), taro))
        .andExpect(jsonPath("$.avatarUrl").value(url));
    mockMvc
        .perform(auth(get("/api/v1/users/taro_dev"), hanako))
        .andExpect(jsonPath("$.avatarUrl").value(url));
    long postId = support.createPostId(taro, "アイコンを変えました");
    support.createComment(taro, postId, "コメント");
    mockMvc
        .perform(auth(get("/api/v1/timeline"), hanako))
        .andExpect(jsonPath("$.items[0].author.avatarUrl").value(url));
    mockMvc
        .perform(auth(get("/api/v1/posts/" + postId + "/comments"), hanako))
        .andExpect(jsonPath("$.items[0].author.avatarUrl").value(url));
  }

  /** 拡張子ではなく中身で形式を決め、保存するキーにも元のファイル名を使わない。 */
  @Test
  void usesDetectedFormatNotFileName() throws Exception {
    upload(taro, file("photo.jpg", TestImages.png(4, 4)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.avatarUrl").value(matchesPattern(AVATAR_URL.formatted("png"))));
  }

  @Test
  void removesExifBeforeSaving() throws Exception {
    String url = avatarUrl(upload(taro, file("gps.jpg", TestImages.jpegWithExif(8, 8, 1))));
    byte[] saved = storage.get(url.substring(InMemoryImageStorage.BASE_URL.length() + 1)).data();
    assertThat(new String(saved, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
  }

  @Test
  void deletesOldImageWhenChanged() throws Exception {
    String first = avatarUrl(upload(taro, file("a.png", TestImages.png(4, 4))));
    String second = avatarUrl(upload(taro, file("b.png", TestImages.png(5, 5))));

    assertThat(second).isNotEqualTo(first);
    assertThat(storage.keys())
        .containsExactly(second.substring(InMemoryImageStorage.BASE_URL.length() + 1));
  }

  @Test
  void deleteResetsToDefaultAndRemovesImage() throws Exception {
    upload(taro, file("a.png", TestImages.png(4, 4))).andExpect(status().isOk());

    mockMvc
        .perform(auth(delete("/api/v1/users/me/avatar"), taro))
        .andExpect(status().isNoContent());

    assertThat(storage.keys()).isEmpty();
    mockMvc
        .perform(auth(get("/api/v1/users/taro_dev"), taro))
        .andExpect(jsonPath("$.avatarUrl").value(nullValue()));
    // 未設定でもう一度消しても 204（冪等）
    mockMvc
        .perform(auth(delete("/api/v1/users/me/avatar"), taro))
        .andExpect(status().isNoContent());
  }

  @Test
  void doesNotAffectOtherUsers() throws Exception {
    upload(hanako, file("h.png", TestImages.png(4, 4))).andExpect(status().isOk());
    upload(taro, file("t.png", TestImages.png(4, 4))).andExpect(status().isOk());
    mockMvc
        .perform(auth(delete("/api/v1/users/me/avatar"), taro))
        .andExpect(status().isNoContent());

    assertThat(storage.keys()).hasSize(1);
    mockMvc
        .perform(auth(get("/api/v1/users/hanako"), taro))
        .andExpect(jsonPath("$.avatarUrl").isNotEmpty());
  }

  @Test
  void rejectsUnsupportedFile() throws Exception {
    upload(taro, file("fake.png", "not an image".getBytes(StandardCharsets.UTF_8)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"))
        .andExpect(jsonPath("$.details[0].field").value("avatar"))
        .andExpect(jsonPath("$.details[0].message").value("JPEG・PNG・WebP の2MB以下の画像を選んでください"));
    upload(taro, file("anim.gif", TestImages.gif(4, 4)))
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));
    assertThat(storage.keys()).isEmpty();
  }

  @Test
  void rejectsTooLargeFile() throws Exception {
    // アイコンの上限（2MB）を超えるが、multipart の上限（5MB）以内
    upload(taro, file("big.jpg", new byte[2 * 1024 * 1024 + 1]))
        .andExpect(status().isContentTooLarge())
        .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
    // multipart の上限も超える
    upload(taro, file("huge.jpg", new byte[5 * 1024 * 1024 + 1]))
        .andExpect(status().isContentTooLarge())
        .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
  }

  @Test
  void requiresFile() throws Exception {
    mockMvc
        .perform(auth(multipart(HttpMethod.PUT, "/api/v1/users/me/avatar"), taro))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.details[0].field").value("avatar"));
  }

  @Test
  void requiresLogin() throws Exception {
    mockMvc
        .perform(
            multipart(HttpMethod.PUT, "/api/v1/users/me/avatar")
                .file(file("a.png", TestImages.png(4, 4))))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(delete("/api/v1/users/me/avatar")).andExpect(status().isUnauthorized());
    assertThat(storage.keys()).isEmpty();
  }

  private ResultActions upload(String token, MockMultipartFile file) throws Exception {
    return mockMvc.perform(
        auth(multipart(HttpMethod.PUT, "/api/v1/users/me/avatar").file(file), token));
  }

  private static MockMultipartFile file(String name, byte[] data) {
    return new MockMultipartFile("avatar", name, "image/png", data);
  }

  private static String avatarUrl(ResultActions result) throws Exception {
    String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return JsonPath.read(body, "$.avatarUrl");
  }
}
