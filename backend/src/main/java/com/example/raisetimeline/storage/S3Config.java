package com.example.raisetimeline.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

/** S3 クライアント。接続先とキーの有無だけで、ローカル（S3 互換ストレージ）と本番（Amazon S3）を切り替える。 */
@Configuration(proxyBeanMethods = false)
public class S3Config {

  @Bean(destroyMethod = "close")
  S3Client s3Client(StorageProperties properties) {
    S3ClientBuilder builder =
        S3Client.builder()
            .region(Region.of(properties.region()))
            .forcePathStyle(properties.pathStyle());
    if (properties.endpoint() != null) {
      builder.endpointOverride(properties.endpoint());
    }
    builder.credentialsProvider(
        properties.hasStaticCredentials()
            ? StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()))
            // 本番は EC2 の IAM ロール。アクセスキーは発行しない（docs/07_infrastructure.md）
            : DefaultCredentialsProvider.builder().build());
    return builder.build();
  }
}
