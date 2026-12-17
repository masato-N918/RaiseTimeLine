package com.example.raisetimeline.post;

import static com.example.raisetimeline.post.PostApiTestSupport.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import com.example.raisetimeline.auth.JwtService;
import com.example.raisetimeline.image.TestImages;
import com.example.raisetimeline.storage.InMemoryImageStorage;
import com.example.raisetimeline.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** 画像付きの投稿（F04 の受け入れ条件）。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class PostImageControllerTest {

  @Autowired MockMvc mockMvc;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired UserRepository userRepository;
  @Autowired JwtService jwtService;
  @Autowired InMemoryImageStorage storage;

  PostApiTestSupport support;
  String taro;

  @BeforeEach
  void setUp() {
    support = new PostApiTestSupport(mockMvc, userRepository, jwtService, jdbcTemplate);
    support.cleanUp();
    storage.clear();
    taro = support.userToken("taro_dev");
  }

  @Test
  void savesImagesInSelectedOrderAndShowsThemOnTimeline() throws Exception {
    String body =
        post("2枚です", image("b.jpg", TestImages.jpeg(30, 20)), image("a.png", TestImages.png(8, 9)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.images", hasSize(2)))
            .andExpect(jsonPath("$.images[0].sortOrder").value(0))
            .andExpect(jsonPath("$.images[0].width").value(30))
            .andExpect(jsonPath("$.images[0].height").value(20))
            .andExpect(jsonPath("$.images[1].sortOrder").value(1))
            .andExpect(jsonPath("$.images[1].width").value(8))
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = ((Number) JsonPath.read(body, "$.id")).longValue();
    String first = JsonPath.read(body, "$.images[0].url");
    String second = JsonPath.read(body, "$.images[1].url");
    // 推測されにくいキー（posts/{postId}/{UUID}.{拡張子}）。元のファイル名は使わない
    String keyPattern =
        "^" + InMemoryImageStorage.BASE_URL + "/posts/" + id + "/[0-9a-f-]{36}\\.%s$";
    assertThat(first).matches(keyPattern.formatted("jpg"));
    assertThat(second).matches(keyPattern.formatted("png"));
    assertThat(storage.keys()).hasSize(2);

    mockMvc
        .perform(auth(get("/api/v1/timeline"), support.userToken("hanako")))
        .andExpect(jsonPath("$.items[0].images[0].url").value(first))
        .andExpect(jsonPath("$.items[0].images[1].url").value(second));
    mockMvc
        .perform(auth(get("/api/v1/posts/" + id), taro))
        .andExpect(jsonPath("$.images", hasSize(2)));
  }

  @Test
  void acceptsImagesWithoutContent() throws Exception {
    post(null, image("a.gif", TestImages.gif(4, 4)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.content").value(""))
        .andExpect(jsonPath("$.images[0].url").value(matchesPattern(".*\\.gif$")));
  }

  @Test
  void removesExifBeforeSaving() throws Exception {
    post("位置情報つき", image("gps.jpg", TestImages.jpegWithExif(8, 8, 1)))
        .andExpect(status().isCreated());

    byte[] saved = storage.get(storage.keys().iterator().next()).data();
    assertThat(new String(saved, StandardCharsets.ISO_8859_1)).doesNotContain("Exif");
  }

  @Test
  void rejectsMoreThanFourImages() throws Exception {
    MockMultipartFile[] five = new MockMultipartFile[5];
    for (int i = 0; i < five.length; i++) {
      five[i] = image(i + ".png", TestImages.png(4, 4));
    }
    post("5枚", five)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOO_MANY_IMAGES"))
        .andExpect(jsonPath("$.details[0].field").value("images"))
        .andExpect(jsonPath("$.details[0].message").value("画像は4枚まで添付できます"));
    assertNothingSaved();
  }

  @Test
  void acceptsFourImages() throws Exception {
    MockMultipartFile[] four = new MockMultipartFile[4];
    for (int i = 0; i < four.length; i++) {
      four[i] = image(i + ".png", TestImages.png(4, 4));
    }
    post("4枚", four).andExpect(status().isCreated()).andExpect(jsonPath("$.images", hasSize(4)));
  }

  /** 拡張子を .png に変えたテキスト。1 枚でも不正なら、ほかの画像も投稿も保存しない。 */
  @Test
  void rejectsFakeImageAndSavesNothing() throws Exception {
    post(
            "偽物まじり",
            image("ok.png", TestImages.png(4, 4)),
            image("fake.png", "not an image".getBytes(StandardCharsets.UTF_8)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"))
        .andExpect(jsonPath("$.details[0].field").value("images"))
        .andExpect(jsonPath("$.details[0].message").value("JPEG・PNG・GIF・WebP の画像を選んでください"));
    assertNothingSaved();
  }

  @Test
  void rejectsTooLargeImage() throws Exception {
    byte[] big = new byte[5 * 1024 * 1024 + 1];
    System.arraycopy(TestImages.png(4, 4), 0, big, 0, 8);
    post("大きい", image("big.png", big))
        .andExpect(status().isContentTooLarge())
        .andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"))
        .andExpect(jsonPath("$.details[0].message").value("1枚5MB以下の画像を選んでください"));
    assertNothingSaved();
  }

  /** 2 枚目の保存で S3 が失敗したら、投稿をロールバックし、保存済みの 1 枚目も消す（F04 5章）。 */
  @Test
  void rollsBackAndDeletesUploadedImagesWhenStorageFails() throws Exception {
    storage.failPutsAfter(1);

    post("失敗する", image("a.png", TestImages.png(4, 4)), image("b.png", TestImages.png(4, 4)))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("STORAGE_ERROR"))
        .andExpect(jsonPath("$.message").value("画像のアップロードに失敗しました。もう一度お試しください"));
    assertNothingSaved();
  }

  /** 画像のある投稿は、本文を空にする編集ができる（画像は変更できない、F05）。 */
  @Test
  void imagePostCanBeEditedToEmptyContent() throws Exception {
    String body =
        post("消す予定の本文", image("a.png", TestImages.png(4, 4)))
            .andReturn()
            .getResponse()
            .getContentAsString();
    long id = ((Number) JsonPath.read(body, "$.id")).longValue();

    mockMvc
        .perform(
            auth(patch("/api/v1/posts/" + id), taro)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").value(""))
        .andExpect(jsonPath("$.images", hasSize(1)));
  }

  private ResultActions post(String content, MockMultipartFile... images) throws Exception {
    MockMultipartHttpServletRequestBuilder request = multipart("/api/v1/posts");
    if (content != null) {
      request.param("content", content);
    }
    for (MockMultipartFile image : images) {
      request.file(image);
    }
    return mockMvc.perform(auth(request, taro));
  }

  private void assertNothingSaved() {
    assertThat(storage.keys()).isEmpty();
    assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM posts", Long.class)).isZero();
    assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM post_images", Long.class))
        .isZero();
  }

  private static MockMultipartFile image(String name, byte[] data) {
    return new MockMultipartFile("images", name, "image/png", data);
  }
}
