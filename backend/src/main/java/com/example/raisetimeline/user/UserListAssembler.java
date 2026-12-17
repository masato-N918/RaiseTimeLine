package com.example.raisetimeline.user;

import com.example.raisetimeline.follow.FollowRelation;
import com.example.raisetimeline.follow.FollowRepository;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.dto.UserListItem;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * ユーザエンティティのリストを、API のユーザ一覧オブジェクトに組み立てる。
 *
 * <p>見ている人から見たフォロー関係（isFollowing・isFollowedBy）は、表示するユーザ id のリストで 1 本の SQL にまとめて取得する（1 人ずつ調べる N+1
 * を避ける／NFR-12。{@code PostResponseAssembler} と同じ考え方）。
 */
@Component
public class UserListAssembler {

  private final FollowRepository followRepository;
  private final ImageStorage imageStorage;

  public UserListAssembler(FollowRepository followRepository, ImageStorage imageStorage) {
    this.followRepository = followRepository;
    this.imageStorage = imageStorage;
  }

  public List<UserListItem> toItems(List<User> users, long viewerId) {
    if (users.isEmpty()) {
      return List.of();
    }
    List<Long> ids = users.stream().map(User::getId).toList();
    Map<Long, FollowRelation> relations =
        followRepository.findRelations(ids, viewerId).stream()
            .collect(Collectors.toMap(FollowRelation::getUserId, Function.identity()));
    return users.stream()
        .map(user -> {
          FollowRelation r = relations.get(user.getId());
          return UserListItem.of(
              user,
              viewerId,
              r != null && r.getFollowing(),
              r != null && r.getFollowedBy(),
              imageStorage);
        })
        .toList();
  }
}
