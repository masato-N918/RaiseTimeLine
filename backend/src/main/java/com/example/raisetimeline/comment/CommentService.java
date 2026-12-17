package com.example.raisetimeline.comment;

import com.example.raisetimeline.comment.dto.CommentResponse;
import com.example.raisetimeline.comment.dto.CreateCommentResponse;
import com.example.raisetimeline.comment.dto.DeleteCommentResponse;
import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.post.PostRepository;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserRepository;
import java.time.Clock;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** コメントの一覧・投稿・削除（F08）。 */
@Service
public class CommentService {

  private final CommentRepository commentRepository;
  private final PostRepository postRepository;
  private final UserRepository userRepository;
  private final Clock clock;
  private final ImageStorage imageStorage;

  public CommentService(
      CommentRepository commentRepository,
      PostRepository postRepository,
      UserRepository userRepository,
      Clock clock,
      ImageStorage imageStorage) {
    this.commentRepository = commentRepository;
    this.postRepository = postRepository;
    this.userRepository = userRepository;
    this.clock = clock;
    this.imageStorage = imageStorage;
  }

  /** コメント一覧（古い順）。続きがあれば最後のコメントの id を nextCursor にする。 */
  @Transactional(readOnly = true)
  public PageResponse<CommentResponse> list(long viewerId, long postId, Long cursor, int limit) {
    requireActivePost(postId);
    // 1 件多く取り、続きがあるかを判定する（COUNT は使わない）
    Limit fetchLimit = Limit.of(limit + 1);
    List<Comment> comments =
        cursor == null
            ? commentRepository.findOldestByPostId(postId, fetchLimit)
            : commentRepository.findNewerByPostId(postId, cursor, fetchLimit);
    boolean hasNext = comments.size() > limit;
    List<Comment> page = hasNext ? comments.subList(0, limit) : comments;
    String nextCursor = hasNext ? page.getLast().getId().toString() : null;
    return new PageResponse<>(
        page.stream().map(c -> CommentResponse.of(c, viewerId, imageStorage)).toList(), nextCursor);
  }

  /** コメントする。削除済みの投稿には 404。 */
  @Transactional
  public CreateCommentResponse create(long userId, long postId, String rawContent) {
    String content = CommentContentPolicy.normalizeAndValidate(rawContent);
    requireActivePost(postId);
    // トークンは有効でもユーザが存在しない場合は、未認証として扱う（PostService#create と同じ）
    User author =
        userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    // 投稿は存在確認済みなので、SELECT せずに参照だけ作る
    Comment comment =
        commentRepository.save(
            new Comment(postRepository.getReferenceById(postId), author, content));
    return new CreateCommentResponse(
        CommentResponse.of(comment, userId, imageStorage),
        commentRepository.countActiveByPostId(postId));
  }

  /** 自分のコメントを論理削除する。ない・削除済みなら 404、本人でなければ 403（F08 9章）。 */
  @Transactional
  public DeleteCommentResponse delete(long userId, long commentId) {
    Comment comment =
        commentRepository
            .findActiveById(commentId)
            .orElseThrow(() -> new ApiException(ErrorCode.COMMENT_NOT_FOUND));
    if (!comment.isWrittenBy(userId)) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    comment.delete(clock.instant());
    // 件数を数える前に論理削除を DB に反映する
    commentRepository.flush();
    long postId = comment.getPost().getId();
    return new DeleteCommentResponse(postId, commentRepository.countActiveByPostId(postId));
  }

  private void requireActivePost(long postId) {
    if (!postRepository.existsActiveById(postId)) {
      throw new ApiException(ErrorCode.POST_NOT_FOUND);
    }
  }
}
