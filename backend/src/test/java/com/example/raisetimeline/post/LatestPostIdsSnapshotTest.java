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

  @Test
  void countsIdsNewerThanSince() {
    when(repository.findLatestActiveIds(any(Limit.class))).thenReturn(List.of(105L, 103L, 101L));

    assertThat(snapshot.countNewerThan(100)).isEqualTo(3);
    assertThat(snapshot.countNewerThan(103)).isEqualTo(1);
    assertThat(snapshot.countNewerThan(105)).isZero();
  }

  @Test
  void readsDatabaseOncePerTtl() {
    when(repository.findLatestActiveIds(any(Limit.class))).thenReturn(List.of(2L, 1L));

    snapshot.countNewerThan(0);
    clock.advance(Duration.ofSeconds(4));
    snapshot.countNewerThan(0);
    verify(repository, times(1)).findLatestActiveIds(Limit.of(LatestPostIdsSnapshot.SIZE));

    clock.advance(Duration.ofSeconds(1));
    snapshot.countNewerThan(0);
    verify(repository, times(2)).findLatestActiveIds(Limit.of(LatestPostIdsSnapshot.SIZE));
  }

  @Test
  void reflectsNewPostsAfterTtl() {
    when(repository.findLatestActiveIds(any(Limit.class)))
        .thenReturn(List.of(1L))
        .thenReturn(List.of(3L, 2L, 1L));

    assertThat(snapshot.countNewerThan(1)).isZero();
    clock.advance(Duration.ofSeconds(5));
    assertThat(snapshot.countNewerThan(1)).isEqualTo(2);
  }

  @Test
  void rebuildsOnlyOnceWhenCalledConcurrently() throws Exception {
    CountDownLatch release = new CountDownLatch(1);
    when(repository.findLatestActiveIds(any(Limit.class)))
        .thenAnswer(invocation -> {
          release.await(5, TimeUnit.SECONDS);
          return List.of(1L);
        });

    ExecutorService executor = Executors.newFixedThreadPool(8);
    try {
      List<Future<Integer>> results =
          java.util.stream.IntStream.range(0, 8)
              .mapToObj(i -> executor.submit(() -> snapshot.countNewerThan(0)))
              .toList();
      Thread.sleep(200);
      release.countDown();
      for (Future<Integer> result : results) {
        assertThat(result.get(5, TimeUnit.SECONDS)).isEqualTo(1);
      }
    } finally {
      executor.shutdownNow();
    }
    verify(repository, times(1)).findLatestActiveIds(any(Limit.class));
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
