package com.example.raisetimeline.post;

import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.dto.UserSummary;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 投稿エンティティを API の投稿オブジェクトに組み立てる。
 *
 * <p>いいね数・コメント数・いいね済みかどうかは、投稿 ID のリストで 1 本の SQL にまとめて取得する（投稿 1 件ごとに SQL を発行しない N+1
 * 対策／NFR-12、docs/04_database.md 5章）。投稿者は呼び出し元が JOIN FETCH で取得済みの前提。画像（F04）は M4
 * で同じようにまとめて取得する処理を足す。それまでは空を返す。
 */
@Component
public class PostResponseAssembler {

  private final PostRepository postRepository;
  private final ImageStorage imageStorage;

  public PostResponseAssembler(PostRepository postRepository, ImageStorage imageStorage) {
    this.postRepository = postRepository;
    this.imageStorage = imageStorage;
  }

  public PostResponse toResponse(Post post, long viewerId) {
    return toResponses(List.of(post), viewerId).getFirst();
  }

  public List<PostResponse> toResponses(List<Post> posts, long viewerId) {
    if (posts.isEmpty()) {
      return List.of();
    }
    List<Long> ids = posts.stream().map(Post::getId).toList();
    Map<Long, PostStats> stats =
        postRepository.findStats(ids, viewerId).stream()
            .collect(Collectors.toMap(PostStats::getPostId, Function.identity()));
    return posts.stream()
        .map(post -> {
          PostStats s = stats.get(post.getId());
          return new PostResponse(
              post.getId(),
              post.getContent(),
              List.of(),
              UserSummary.from(post.getAuthor(), imageStorage),
              s == null ? 0 : s.getLikeCount(),
              s == null ? 0 : s.getCommentCount(),
              s != null && s.getLikedByMe(),
              post.isWrittenBy(viewerId),
              post.getCreatedAt(),
              post.getEditedAt());
        })
        .toList();
  }
}
