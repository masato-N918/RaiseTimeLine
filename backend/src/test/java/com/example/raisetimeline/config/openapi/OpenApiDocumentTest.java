package com.example.raisetimeline.config.openapi;

import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.raisetimeline.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * API 仕様書（docs/api/openapi.yaml）の生成と、実装とのずれの確認（docs/05_api.md 4章）。
 *
 * <p>通常のテストでは、実装から生成した仕様書とコミット済みのファイルを比べ、違えば失敗する。API を変えたら {@code ./gradlew
 * updateOpenApi}（システムプロパティ openapi.update=true でこのテストを実行）でファイルを更新してコミットする。
 */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OpenApiDocumentTest {

  private static final String UPDATE_COMMAND = "./gradlew updateOpenApi";

  @Autowired MockMvc mockMvc;

  @Test
  void openApiDocumentIsUpToDate() throws Exception {
    String generated =
        normalize(
            mockMvc
                .perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8));
    Path file = Path.of(System.getProperty("openapi.file", "../docs/api/openapi.yaml"));

    if (Boolean.getBoolean("openapi.update")) {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, generated, StandardCharsets.UTF_8);
      return;
    }

    if (!Files.exists(file)) {
      fail("%s がありません。%s で生成してください", file, UPDATE_COMMAND);
    }
    String committed = normalize(Files.readString(file, StandardCharsets.UTF_8));
    if (!committed.equals(generated)) {
      fail(
          "API 仕様書 %s が実装と違います（%s）。%s で更新してコミットしてください",
          file, firstDifference(committed, generated), UPDATE_COMMAND);
    }
  }

  /** 改行コードを LF にそろえ、末尾の改行を 1 つにする（Windows でも同じ結果にするため）。 */
  private static String normalize(String text) {
    return text.replace("\r\n", "\n").stripTrailing() + "\n";
  }

  private static String firstDifference(String committed, String generated) {
    String[] a = committed.split("\n", -1);
    String[] b = generated.split("\n", -1);
    for (int i = 0; i < Math.max(a.length, b.length); i++) {
      String left = i < a.length ? a[i] : "(なし)";
      String right = i < b.length ? b[i] : "(なし)";
      if (!left.equals(right)) {
        return "%d 行目 ファイル: %s / 実装: %s".formatted(i + 1, left.strip(), right.strip());
      }
    }
    return "差分なし";
  }
}
