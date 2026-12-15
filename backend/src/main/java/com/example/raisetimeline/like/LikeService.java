package com.example.raisetimeline.like;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.CreatedAtIdCursor;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.like.dto.LikeStatusResponse;
import com.example.raisetimeline.post.PostRepository;
import com.example.raisetimeline.user.UserListAssembler;
import com.example.raisetimeline.user.dto.UserListItem;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** いいね・取り消し・いいねしたユーザ一覧（F07）。 */
@Service
public class LikeService {

  private final LikeRepository likeRepository;
  private final PostRepository postRepository;
  private final UserListAssembler userListAssembler;

  public LikeService(
      LikeRepository likeRepository,
      PostRepository postRepository,
      UserListAssembler userListAssembler) {
    this.likeRepository = likeRepository;
    this.postRepository = postRepository;
    this.userListAssembler = userListAssembler;
  }

  /** いいねする。いいね済みでも成功し、件数は増えない（冪等）。 */
  @Transactional
  public LikeStatusResponse like(long userId, long postId) {
    requireActivePost(postId);
    likeRepository.insertIfAbsent(userId, postId);
    return new LikeStatusResponse(postId, likeRepository.countByPostId(postId), true);
  }

  /** いいねを取り消す。いいねしていなくても成功する（冪等）。 */
  @Transactional
  public LikeStatusResponse unlike(long userId, long postId) {
    requireActivePost(postId);
    likeRepository.deleteByUserIdAndPostId(userId, postId);
    return new LikeStatusResponse(postId, likeRepository.countByPostId(postId), false);
  }

  /** いいねしたユーザ一覧（いいねした日時の新しい順）。 */
  @Transactional(readOnly = true)
  public PageResponse<UserListItem> likers(long viewerId, long postId, String cursor, int limit) {
    requireActivePost(postId);
    // 1 件多く取り、続きがあるかを判定する（COUNT は使わない）
    Limit fetchLimit = Limit.of(limit + 1);
    List<Like> likes;
    if (cursor == null) {
      likes = likeRepository.findLatestByPostId(postId, fetchLimit);
    } else {
      CreatedAtIdCursor c = CreatedAtIdCursor.decode(cursor);
      likes = likeRepository.findOlderByPostId(postId, c.createdAt(), c.id(), fetchLimit);
    }
    boolean hasNext = likes.size() > limit;
    List<Like> page = hasNext ? likes.subList(0, limit) : likes;
    String nextCursor = hasNext ? cursorOf(page.getLast()) : null;
    // フォロー状態は表示するユーザの id でまとめて取る（N+1 を避ける）
    List<UserListItem> items =
        userListAssembler.toItems(page.stream().map(Like::getUser).toList(), viewerId);
    return new PageResponse<>(items, nextCursor);
  }

  private static String cursorOf(Like like) {
    return new CreatedAtIdCursor(like.getCreatedAt(), like.getId().userId()).encode();
  }

  /** 削除済みの投稿にはいいねできない（404）。 */
  private void requireActivePost(long postId) {
    if (!postRepository.existsActiveById(postId)) {
      throw new ApiException(ErrorCode.POST_NOT_FOUND);
    }
  }
}
