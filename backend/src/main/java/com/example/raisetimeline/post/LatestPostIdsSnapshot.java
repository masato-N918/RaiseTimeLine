package com.example.raisetimeline.post;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.LongPredicate;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

/**
 * 新着件数（GET /timeline/new-count）のための「最新の有効な投稿 id」のスナップショット。
 *
 * <p>見ている本人の投稿は数えない（本人の投稿は、投稿した時点で画面の一覧に入っているため）。
 *
 * <p>新着件数は全員が一定間隔で問い合わせるので、そのたびに DB を読むと利用者数に比例して負荷が増える。そこで最新 {@value #SIZE} 件の id を短い時間 （既定 5
 * 秒）だけメモリに持ち、件数はその中から数える。DB を読むのはサーバ 1 台あたり TTL に 1 回だけになる。
 *
 * <p>全員に共通の値を短い TTL で作り直すだけなので、サーバが複数台でもずれは最大 TTL 分に収まる（新着の件数表示だけの話で、一覧には影響しない）。
 */
@Component
public class LatestPostIdsSnapshot {

  /** 数える上限。これ以上は「99+」と表示するので、正確な件数はいらない。 */
  static final int SIZE = 100;

  private final PostRepository postRepository;
  private final TimelineProperties properties;
  private final Clock clock;

  private volatile Snapshot snapshot;

  public LatestPostIdsSnapshot(
      PostRepository postRepository, TimelineProperties properties, Clock clock) {
    this.postRepository = postRepository;
    this.properties = properties;
    this.clock = clock;
  }

  /** since より新しい、viewerId 以外のユーザの有効な投稿の数（最大 {@value #SIZE}）。「すべて」タイムライン用。 */
  public int countNewerThan(long since, long viewerId) {
    return countNewerThan(since, viewerId, authorId -> true);
  }

  /**
   * since より新しい、viewerId 以外のユーザの有効な投稿のうち、投稿者が countAuthor に当てはまるものの数（最大 {@value #SIZE}）。
   *
   * <p>「フォロー中」では countAuthor にフォロー中のユーザだけを渡す。持っているのは全体の最新 {@value #SIZE}
   * 件なので、その間に他の人の投稿がたくさんあると、フォロー中の新着を少なめに数えることがある（件数表示だけの話で、一覧には影響しない）。
   */
  public int countNewerThan(long since, long viewerId, LongPredicate countAuthor) {
    // posts は新しい順（降順）。since 以下の id が出てきたらそこで終わり
    int count = 0;
    for (LatestPost post : current().posts()) {
      if (post.id() <= since) {
        break;
      }
      if (post.authorId() != viewerId && countAuthor.test(post.authorId())) {
        count++;
      }
    }
    return count;
  }

  private Snapshot current() {
    Instant now = clock.instant();
    Snapshot s = snapshot;
    if (s != null && now.isBefore(s.expiresAt())) {
      return s;
    }
    synchronized (this) {
      // 待っている間に別のスレッドが作り直していたら、それを使う（DB を読むのは 1 回だけ）
      s = snapshot;
      if (s != null && clock.instant().isBefore(s.expiresAt())) {
        return s;
      }
      List<LatestPost> posts = List.copyOf(postRepository.findLatestActive(Limit.of(SIZE)));
      s = new Snapshot(posts, clock.instant().plus(properties.newCountTtl()));
      snapshot = s;
      return s;
    }
  }

  private record Snapshot(List<LatestPost> posts, Instant expiresAt) {}
}
