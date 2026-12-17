package com.example.raisetimeline.post;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse.FieldErrorDetail;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.follow.FollowRepository;
import com.example.raisetimeline.image.ImagePolicy;
import com.example.raisetimeline.image.ImageProcessor;
import com.example.raisetimeline.image.ProcessedImage;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 投稿（F03）、投稿の編集・削除（F05）、タイムライン「すべて」「フォロー中」（F06）。 */
@Service
public class PostService {

  private final PostRepository postRepository;
  private final PostImageRepository postImageRepository;
  private final UserRepository userRepository;
  private final PostResponseAssembler assembler;
  private final LatestPostIdsSnapshot latestPostIds;
  private final FollowRepository followRepository;
  private final ImageProcessor imageProcessor;
  private final ImageStorage imageStorage;
  private final Clock clock;

  public PostService(
      PostRepository postRepository,
      PostImageRepository postImageRepository,
      UserRepository userRepository,
      PostResponseAssembler assembler,
      LatestPostIdsSnapshot latestPostIds,
      FollowRepository followRepository,
      ImageProcessor imageProcessor,
      ImageStorage imageStorage,
      Clock clock) {
    this.postRepository = postRepository;
    this.postImageRepository = postImageRepository;
    this.userRepository = userRepository;
    this.assembler = assembler;
    this.latestPostIds = latestPostIds;
    this.followRepository = followRepository;
    this.imageProcessor = imageProcessor;
    this.imageStorage = imageStorage;
    this.clock = clock;
  }

  /**
   * 投稿する（F03）。画像（F04）は最大 4 枚、選んだ順に保存する。本文と画像のどちらか一方は必須。
   *
   * <p>流れ（F04 6章）：すべての画像を検証して EXIF を消す → 投稿を INSERT（id が決まる）→ 画像を {@code
   * posts/{postId}/{UUID}.{拡張子}} に保存 → post_images を INSERT。途中で失敗してロールバックしたら、保存済みの画像を消す。
   */
  @Transactional
  public PostResponse create(long userId, String rawContent, List<byte[]> imageFiles) {
    if (imageFiles.size() > ImagePolicy.MAX_POST_IMAGES) {
      throw new ApiException(
          ErrorCode.TOO_MANY_IMAGES,
          List.of(new FieldErrorDetail("images", ErrorCode.TOO_MANY_IMAGES.defaultMessage())));
    }
    String content = PostContentPolicy.normalizeAndValidate(rawContent, !imageFiles.isEmpty());
    // 1 枚でも不正なら、何も保存しないうちに断る
    List<ProcessedImage> images =
        imageFiles.stream().map(f -> imageProcessor.process(f, ImagePolicy.POST)).toList();
    // トークンは有効でもユーザが存在しない場合は、未認証として扱う（AuthService#me と同じ）
    User author =
        userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    Post post = postRepository.save(new Post(author, content));
    List<String> uploaded = deleteOnRollback();
    for (int i = 0; i < images.size(); i++) {
      ProcessedImage image = images.get(i);
      // 推測されにくいキーにする。元のファイル名は使わない
      String key =
          "posts/%d/%s.%s".formatted(post.getId(), UUID.randomUUID(), image.format().extension());
      imageStorage.put(key, image.data(), image.format().contentType());
      uploaded.add(key);
      postImageRepository.save(new PostImage(post, key, i, image.width(), image.height()));
    }
    postImageRepository.flush();
    return assembler.toResponse(post, userId);
  }

  /** トランザクションがロールバックしたら、返したリストに入っているキーの画像を消す。 */
  private List<String> deleteOnRollback() {
    List<String> keys = new ArrayList<>();
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
              keys.forEach(imageStorage::delete);
            }
          }
        });
    return keys;
  }

  /** 投稿 1 件（F03）。削除済みは 404。 */
  @Transactional(readOnly = true)
  public PostResponse get(long userId, long postId) {
    return assembler.toResponse(findActive(postId), userId);
  }

  /** 本文を編集する（F05）。本人だけ。 */
  @Transactional
  public PostResponse update(long userId, long postId, String rawContent) {
    Post post = findOwn(userId, postId);
    // 画像は変更できないので、画像のない投稿では本文が必須（画像があれば本文を空にできる）
    String content =
        PostContentPolicy.normalizeAndValidate(
            rawContent, postImageRepository.existsByPostId(postId));
    post.edit(content, clock.instant());
    postRepository.flush();
    return assembler.toResponse(post, userId);
  }

  /** 論理削除する（F05）。本人だけ。 */
  @Transactional
  public void delete(long userId, long postId) {
    findOwn(userId, postId).delete(clock.instant());
  }

  /**
   * タイムライン（F06）。「すべて」は全ユーザ、「フォロー中」は自分とフォロー中ユーザの投稿。新しい順に limit 件。続きがあれば最後の投稿の id を nextCursor にする。
   */
  @Transactional(readOnly = true)
  public PageResponse<PostResponse> timeline(
      long userId, TimelineType type, Long cursor, int limit) {
    // 1 件多く取り、続きがあるかを判定する（COUNT は使わない）
    Limit fetchLimit = Limit.of(limit + 1);
    List<Post> posts =
        switch (type) {
          case ALL ->
              cursor == null
                  ? postRepository.findLatest(fetchLimit)
                  : postRepository.findOlderThan(cursor, fetchLimit);
          case FOLLOWING ->
              cursor == null
                  ? postRepository.findFollowingLatest(userId, fetchLimit)
                  : postRepository.findFollowingOlderThan(userId, cursor, fetchLimit);
        };
    return toPage(posts, limit, userId);
  }

  /** あるユーザの投稿一覧（F09）。タイムラインと同じく新しい順に limit 件。 */
  @Transactional(readOnly = true)
  public PageResponse<PostResponse> postsByAuthor(
      long viewerId, long authorId, Long cursor, int limit) {
    Limit fetchLimit = Limit.of(limit + 1);
    List<Post> posts =
        cursor == null
            ? postRepository.findLatestByAuthor(authorId, fetchLimit)
            : postRepository.findOlderByAuthor(authorId, cursor, fetchLimit);
    return toPage(posts, limit, viewerId);
  }

  /** limit + 1 件取った結果から 1 ページを作る。続きがあれば最後の投稿の id を nextCursor にする。 */
  private PageResponse<PostResponse> toPage(List<Post> posts, int limit, long viewerId) {
    boolean hasNext = posts.size() > limit;
    List<Post> page = hasNext ? posts.subList(0, limit) : posts;
    String nextCursor = hasNext ? page.getLast().getId().toString() : null;
    return new PageResponse<>(assembler.toResponses(page, viewerId), nextCursor);
  }

  /**
   * since より新しい他のユーザの投稿の数（F06 の新着表示）。投稿はメモリのスナップショットから数える。
   *
   * <p>「フォロー中」は、フォロー中のユーザ id を取り（主キーのインデックスで 1 本）、その人たちの投稿だけを数える。
   */
  @Transactional(readOnly = true)
  public int countNewerThan(long userId, TimelineType type, long since) {
    if (type == TimelineType.ALL) {
      return latestPostIds.countNewerThan(since, userId);
    }
    Set<Long> followees = new HashSet<>(followRepository.findFolloweeIds(userId));
    if (followees.isEmpty()) {
      return 0;
    }
    return latestPostIds.countNewerThan(since, userId, followees::contains);
  }

  private Post findActive(long postId) {
    return postRepository
        .findActiveById(postId)
        .orElseThrow(() -> new ApiException(ErrorCode.POST_NOT_FOUND));
  }

  /** 存在しない・削除済みなら 404、本人でなければ 403（F05 6章の順）。 */
  private Post findOwn(long userId, long postId) {
    Post post = findActive(postId);
    if (!post.isWrittenBy(userId)) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    return post;
  }
}
