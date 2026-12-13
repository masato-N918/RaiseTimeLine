package com.example.raisetimeline.post;

import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.user.dto.UserSummary;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 投稿エンティティを API の投稿オブジェクトに組み立てる。
 *
 * <p>いいね数・コメント数・いいね済みかどうか・画像は、M3（F07・F08）と M4（F04）で「投稿 ID のリストでまとめて集計する」処理をここに足す （投稿 1 件ごとに SQL
 * を発行しない／NFR-12、docs/04_database.md 5章）。それまでは 0・false・空を返す。
 */
@Component
public class PostResponseAssembler {

  public PostResponse toResponse(Post post, long viewerId) {
    return toResponses(List.of(post), viewerId).getFirst();
  }

  public List<PostResponse> toResponses(List<Post> posts, long viewerId) {
    return posts.stream()
        .map(post ->
            new PostResponse(
                post.getId(),
                post.getContent(),
                List.of(),
                UserSummary.from(post.getAuthor()),
                0,
                0,
                false,
                post.isWrittenBy(viewerId),
                post.getCreatedAt(),
                post.getEditedAt()))
        .toList();
  }
}
