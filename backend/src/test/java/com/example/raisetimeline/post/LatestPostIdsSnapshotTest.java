package com.example.raisetimeline.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Limit;

/** 新着件数のスナップショット：DB を読むのは TTL に 1 回だけ。 */
class LatestPostIdsSnapshotTest {

  private final PostRepository repository = mock(PostRepository.class);
  private final MutableClock clock = new MutableClock(Instant.parse("2026-12-13T00:00:00Z"));
  private final LatestPostIdsSnapshot snapshot =
      new LatestPostIdsSnapshot(repository, new TimelineProperties(Duration.ofSeconds(5)), clock);

  private static final long VIEWER = 1;
  private static final long OTHER = 2;

  private static List<LatestPost> others(long... ids) {
    return java.util.Arrays.stream(ids).mapToObj(id -> new LatestPost(id, OTHER)).toList();
  }

  @Test
  void countsIdsNewerThanSince() {
    when(repository.findLatestActive(any(Limit.class))).thenReturn(others(105, 103, 101));

    assertThat(snapshot.countNewerThan(100, VIEWER)).isEqualTo(3);
    assertThat(snapshot.countNewerThan(103, VIEWER)).isEqualTo(1);
    assertThat(snapshot.countNewerThan(105, VIEWER)).isZero();
  }

  @Test
  void doesNotCountViewersOwnPosts() {
    // 自分の投稿（104・102）は画面の一覧に入っているので数えない
    when(repository.findLatestActive(any(Limit.class)))
        .thenReturn(
            List.of(
                new LatestPost(105, OTHER),
                new LatestPost(104, VIEWER),
                new LatestPost(103, OTHER),
                new LatestPost(102, VIEWER)));

    assertThat(snapshot.countNewerThan(100, VIEWER)).isEqualTo(2);
    assertThat(snapshot.countNewerThan(100, OTHER)).isEqualTo(2);
  }

  @Test
  void countsOnlyAuthorsMatchingFilter() {
    // 「フォロー中」：フォロー中のユーザ（OTHER）の投稿だけを数え、フォローしていない人（3）の投稿は数えない
    long stranger = 3;
    when(repository.findLatestActive(any(Limit.class)))
        .thenReturn(
            List.of(
                new LatestPost(105, OTHER),
                new LatestPost(104, stranger),
                new LatestPost(103, VIEWER),
                new LatestPost(102, OTHER)));

    assertThat(snapshot.countNewerThan(100, VIEWER, authorId -> authorId == OTHER)).isEqualTo(2);
    assertThat(snapshot.countNewerThan(100, VIEWER, authorId -> false)).isZero();
  }

  @Test
  void readsDatabaseOncePerTtl() {
    when(repository.findLatestActive(any(Limit.class))).thenReturn(others(2, 1));

    snapshot.countNewerThan(0, VIEWER);
    clock.advance(Duration.ofSeconds(4));
    snapshot.countNewerThan(0, VIEWER);
    verify(repository, times(1)).findLatestActive(Limit.of(LatestPostIdsSnapshot.SIZE));

    clock.advance(Duration.ofSeconds(1));
    snapshot.countNewerThan(0, VIEWER);
    verify(repository, times(2)).findLatestActive(Limit.of(LatestPostIdsSnapshot.SIZE));
  }

  @Test
  void reflectsNewPostsAfterTtl() {
    when(repository.findLatestActive(any(Limit.class)))
        .thenReturn(others(1))
        .thenReturn(others(3, 2, 1));

    assertThat(snapshot.countNewerThan(1, VIEWER)).isZero();
    clock.advance(Duration.ofSeconds(5));
    assertThat(snapshot.countNewerThan(1, VIEWER)).isEqualTo(2);
  }

  @Test
  void rebuildsOnlyOnceWhenCalledConcurrently() throws Exception {
    CountDownLatch release = new CountDownLatch(1);
    when(repository.findLatestActive(any(Limit.class)))
        .thenAnswer(invocation -> {
          release.await(5, TimeUnit.SECONDS);
          return others(1);
        });

    ExecutorService executor = Executors.newFixedThreadPool(8);
    try {
      List<Future<Integer>> results =
          java.util.stream.IntStream.range(0, 8)
              .mapToObj(i -> executor.submit(() -> snapshot.countNewerThan(0, VIEWER)))
              .toList();
      Thread.sleep(200);
      release.countDown();
      for (Future<Integer> result : results) {
        assertThat(result.get(5, TimeUnit.SECONDS)).isEqualTo(1);
      }
    } finally {
      executor.shutdownNow();
    }
    verify(repository, times(1)).findLatestActive(any(Limit.class));
  }

  /** テスト用に進められる時計。 */
  private static final class MutableClock extends Clock {
    private final AtomicReference<Instant> now;

    MutableClock(Instant start) {
      this.now = new AtomicReference<>(start);
    }

    void advance(Duration duration) {
      now.updateAndGet(i -> i.plus(duration));
    }

    @Override
    public Instant instant() {
      return now.get();
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }
  }
}
