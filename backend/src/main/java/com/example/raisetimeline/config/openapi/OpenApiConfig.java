package com.example.raisetimeline.config.openapi;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 仕様書（OpenAPI）の全体設定（docs/05_api.md 4章）。
 *
 * <p>生成した仕様書は OpenApiDocumentTest が docs/api/openapi.yaml に書き出す。springdoc 自体は local
 * プロファイル（とそのテスト）のときだけ有効で、本番では /v3/api-docs・Swagger UI は 404 になる。
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

  static final String BEARER_AUTH = "bearerAuth";

  public static final String TAG_AUTH = "認証";
  public static final String TAG_POST = "投稿";
  public static final String TAG_TIMELINE = "タイムライン";
  public static final String TAG_LIKE = "いいね";
  public static final String TAG_COMMENT = "コメント";
  public static final String TAG_USER = "ユーザ";
  public static final String TAG_FOLLOW = "フォロー";
  private static final String ERROR_SCHEMA_REF = "#/components/schemas/ErrorResponse";

  @Bean
  OpenAPI openApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("RaiseTimeLine API")
                .version("v1")
                .description(
                    """
                    X（旧Twitter）のようなテキスト主体の SNS の REST API。

                    - 共通仕様（日時・ページング・エラーの形）は docs/05_api.md、各 API の業務ルールは \
                    docs/02_features/ の機能定義書を参照
                    - summary の先頭の番号（A10 など）は docs/05_api.md 3章のエンドポイント一覧の No
                    - 認証：`Authorization: Bearer <アクセストークン>`。登録・ログインのレスポンスの \
                    accessToken を右上の Authorize に入れると試せる
                    """))
        // 実行した環境のホスト名が入ると、生成のたびに差分が出るため固定する
        .servers(List.of(new Server().url("/")))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER_AUTH,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("アクセストークン（有効期間 15 分、F02）")))
        .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH))
        // Swagger UI に表示する順番（Controller の @Tag の name と合わせる）
        .tags(
            List.of(
                tag(TAG_AUTH, "F01 ユーザ登録・F02 認証（A01〜A05）"),
                tag(TAG_POST, "F03 投稿・F04 画像投稿・F05 投稿の編集・削除（A10〜A13）"),
                tag(TAG_TIMELINE, "F06 タイムライン（A20・A21）"),
                tag(TAG_LIKE, "F07 いいね（A30〜A32）"),
                tag(TAG_COMMENT, "F08 コメント（A40〜A42）"),
                tag(TAG_USER, "F09 プロフィール（A50〜A54）"),
                tag(TAG_FOLLOW, "F10 フォロー（A60〜A63）")));
  }

  private static Tag tag(String name, String description) {
    return new Tag().name(name).description(description);
  }

  /** 共通のエラーレスポンス（ErrorResponse）の形を components に登録する。 */
  @Bean
  OpenApiCustomizer errorResponseSchemaCustomizer() {
    return openApi -> {
      @SuppressWarnings("rawtypes")
      Map<String, Schema> schemas = ModelConverters.getInstance(true).readAll(ErrorResponse.class);
      schemas.forEach(openApi.getComponents()::addSchemas);
    };
  }

  /**
   * 各 API にエラーレスポンスを付ける。全 API 共通のもの（400・500、認証が必要なら 401）と、{@link ApiErrors} に書いたものを HTTP
   * ステータスごとにまとめ、ErrorCode のコード名・メッセージを説明と例にする。
   */
  @Bean
  OperationCustomizer errorResponsesCustomizer() {
    return (operation, handlerMethod) -> {
      boolean isPublic = handlerMethod.hasMethodAnnotation(SecurityRequirements.class);
      if (isPublic && operation.getSecurity() == null) {
        // 空の security で、全体に付けた bearerAuth を打ち消す
        operation.setSecurity(new ArrayList<>());
      }
      Set<ErrorCode> codes = new LinkedHashSet<>();
      codes.add(ErrorCode.VALIDATION_ERROR);
      if (!isPublic) {
        codes.add(ErrorCode.UNAUTHORIZED);
      }
      ApiErrors apiErrors = handlerMethod.getMethodAnnotation(ApiErrors.class);
      if (apiErrors != null) {
        codes.addAll(List.of(apiErrors.value()));
      }
      codes.add(ErrorCode.INTERNAL_ERROR);

      Map<Integer, List<ErrorCode>> byStatus =
          codes.stream()
              .collect(
                  Collectors.groupingBy(
                      code -> code.status().value(), TreeMap::new, Collectors.toList()));
      ApiResponses responses = operation.getResponses();
      byStatus.forEach((status, statusCodes) -> {
        String key = String.valueOf(status);
        ApiResponse existing = responses.get(key);
        if (existing != null && existing.getContent() != null) {
          // A04 のように、Controller 側で 401 などの中身を明示したものはそのまま使う
          return;
        }
        responses.addApiResponse(key, errorResponse(statusCodes));
      });
      return operation;
    };
  }

  private static ApiResponse errorResponse(List<ErrorCode> codes) {
    String description =
        codes.stream()
            .map(code -> "`" + code.name() + "`: " + code.defaultMessage())
            .collect(Collectors.joining("\n\n"));
    Map<String, Example> examples = new LinkedHashMap<>();
    for (ErrorCode code : codes) {
      Map<String, Object> value = new LinkedHashMap<>();
      value.put("code", code.name());
      value.put("message", code.defaultMessage());
      value.put("details", new ArrayList<>());
      examples.put(code.name(), new Example().value(value));
    }
    MediaType mediaType =
        new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF)).examples(examples);
    return new ApiResponse()
        .description(description)
        .content(new Content().addMediaType("application/json", mediaType));
  }
}
