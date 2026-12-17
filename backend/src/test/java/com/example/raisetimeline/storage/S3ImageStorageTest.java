package com.example.raisetimeline.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3 互換ストレージ（SeaweedFS）を Testcontainers で起動し、保存・URL（公開 URL と署名付き URL）・削除を確かめる。AWS にはつながない。 */
@Testcontainers
class S3ImageStorageTest {

  static final String BUCKET = "test-images";

  @Container
  static final GenericContainer<?> seaweedfs =
      new GenericContainer<>("chrislusf/seaweedfs:4.58")
          .withCommand("server", "-dir=/data", "-s3", "-s3.port=8333")
          .withExposedPorts(8333)
          .waitingFor(
              Wait.forHttp("/healthz").forPort(8333).withStartupTimeout(Duration.ofSeconds(90)));

  static String endpoint;
  static S3Client client;
  static S3Presigner presigner;
  static S3ImageStorage storage;
  final HttpClient http = HttpClient.newHttpClient();

  @BeforeAll
  static void setUp() {
    endpoint = "http://" + seaweedfs.getHost() + ":" + seaweedfs.getMappedPort(8333);
    StorageProperties properties = properties(BUCKET, endpoint + "/" + BUCKET + "/");
    client = new S3Config().s3Client(properties);
    presigner = new S3Config().s3Presigner(properties);
    client.createBucket(b -> b.bucket(BUCKET));
    storage = new S3ImageStorage(client, presigner, properties);
  }

  @AfterAll
  static void tearDown() {
    client.close();
    presigner.close();
  }

  /** publicBaseUrl が null なら署名付き URL を使う。 */
  static StorageProperties properties(String bucket, String publicBaseUrl) {
    return new StorageProperties(
        URI.create(endpoint),
        "ap-northeast-1",
        bucket,
        publicBaseUrl,
        Duration.ofMinutes(10),
        "test",
        "test",
        true);
  }

  @Test
  void putsAndServesImageAtUrl() throws Exception {
    byte[] data = {1, 2, 3, 4};
    storage.put("avatars/1/a.png", data, "image/png");

    String url = storage.urlFor("avatars/1/a.png");
    // 末尾の / は取り除いてつなぐ
    assertThat(url).endsWith("/" + BUCKET + "/avatars/1/a.png").doesNotContain(BUCKET + "//");
    HttpResponse<byte[]> response = get(url);
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).isEqualTo(data);
    assertThat(response.headers().firstValue("Content-Type")).hasValue("image/png");
    assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("immutable");
  }

  /** publicBaseUrl を指定しないときは、期限付きの署名付き URL を返す（ローカル開発の S3）。 */
  @Test
  void returnsPresignedUrlWhenNoPublicBaseUrl() throws Exception {
    S3ImageStorage presigned = new S3ImageStorage(client, presigner, properties(BUCKET, null));
    byte[] data = {9, 8, 7};
    presigned.put("posts/1/c.png", data, "image/png");

    String url = presigned.urlFor("posts/1/c.png");

    assertThat(url)
        .startsWith(endpoint + "/" + BUCKET + "/posts/1/c.png?")
        .contains("X-Amz-Signature=", "X-Amz-Expires=600");
    HttpResponse<byte[]> response = get(url);
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).isEqualTo(data);
    assertThat(presigned.urlFor(null)).isNull();
  }

  @Test
  void deletesImage() throws Exception {
    storage.put("avatars/1/b.png", new byte[] {1}, "image/png");

    storage.delete("avatars/1/b.png");

    assertThat(get(storage.urlFor("avatars/1/b.png")).statusCode()).isEqualTo(404);
    // 無いものを消しても例外にしない
    storage.delete("avatars/1/b.png");
  }

  @Test
  void urlIsNullWhenKeyIsNull() {
    assertThat(storage.urlFor(null)).isNull();
  }

  @Test
  void putFailureBecomesStorageError() {
    S3ImageStorage broken =
        new S3ImageStorage(client, presigner, properties("no-such-bucket", "http://example.test"));

    assertThatThrownBy(() -> broken.put("x.png", new byte[] {1}, "image/png"))
        .isInstanceOfSatisfying(
            ApiException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo(ErrorCode.STORAGE_ERROR));
  }

  private HttpResponse<byte[]> get(String url) throws Exception {
    return http.send(
        HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
  }
}
