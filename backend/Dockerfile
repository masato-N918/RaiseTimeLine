# 本番（ECS Fargate・ARM64）用のイメージ。先に ./gradlew bootJar で jar を作っておく（infra/deploy.sh がまとめて行う）。
# RUN を使わないので、x86 の PC や CI でも arm64 のイメージをエミュレーションなしで作れる
FROM amazoncorretto:25-al2023-headless

WORKDIR /app
COPY build/libs/raisetimeline-*.jar app.jar

# root で動かさない
USER 1000:1000

# ヒープはタスクのメモリ（2GB）の半分。性能テスト（bootRunPerf）と同じ約 1GB にする
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
