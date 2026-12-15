package com.example.raisetimeline.follow;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.CreatedAtIdCursor;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.follow.dto.FollowStatusResponse;
import com.example.raisetimeline.user.User;
import com.example.raisetimeline.user.UserListAssembler;
import com.example.raisetimeline.user.UserService;
import com.example.raisetimeline.user.dto.UserListItem;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** フォロー・解除と、フォロー中一覧・フォロワー一覧（F10）。 */
@Service
public class FollowService {

  private final FollowRepository followRepository;
  private final UserService userService;
  private final UserListAssembler userListAssembler;

  public FollowService(
      FollowRepository followRepository,
      UserService userService,
      UserListAssembler userListAssembler) {
    this.followRepository = followRepository;
    this.userService = userService;
    this.userListAssembler = userListAssembler;
  }

  /** フォローする。フォロー済みでも成功し、件数は増えない（冪等）。自分自身は 400。 */
  @Transactional
  public FollowStatusResponse follow(long viewerId, String username) {
    User target = findOther(viewerId, username);
    followRepository.insertIfAbsent(viewerId, target.getId());
    return status(viewerId, target, true);
  }

  /** フォローを解除する。フォローしていなくても成功する（冪等）。 */
  @Transactional
  public FollowStatusResponse unfollow(long viewerId, String username) {
    User target = findOther(viewerId, username);
    followRepository.deleteByIds(viewerId, target.getId());
    return status(viewerId, target, false);
  }

  /** username がフォローしている人（フォローした日時の新しい順）。 */
  @Transactional(readOnly = true)
  public PageResponse<UserListItem> following(
      long viewerId, String username, String cursor, int limit) {
    long userId = userService.findByUsername(username).getId();
    Limit fetchLimit = Limit.of(limit + 1);
    List<Follow> follows;
    if (cursor == null) {
      follows = followRepository.findLatestFollowing(userId, fetchLimit);
    } else {
      CreatedAtIdCursor c = CreatedAtIdCursor.decode(cursor);
      follows = followRepository.findOlderFollowing(userId, c.createdAt(), c.id(), fetchLimit);
    }
    return toPage(follows, limit, viewerId, Follow::getFollowee);
  }

  /** username をフォローしている人（フォローされた日時の新しい順）。 */
  @Transactional(readOnly = true)
  public PageResponse<UserListItem> followers(
      long viewerId, String username, String cursor, int limit) {
    long userId = userService.findByUsername(username).getId();
    Limit fetchLimit = Limit.of(limit + 1);
    List<Follow> follows;
    if (cursor == null) {
      follows = followRepository.findLatestFollowers(userId, fetchLimit);
    } else {
      CreatedAtIdCursor c = CreatedAtIdCursor.decode(cursor);
      follows = followRepository.findOlderFollowers(userId, c.createdAt(), c.id(), fetchLimit);
    }
    return toPage(follows, limit, viewerId, Follow::getFollower);
  }

  /** limit + 1 件取った結果から 1 ページを作る。user は一覧に出す側のユーザ（フォロー中なら followee、フォロワーなら follower）。 */
  private PageResponse<UserListItem> toPage(
      List<Follow> follows, int limit, long viewerId, Function<Follow, User> user) {
    boolean hasNext = follows.size() > limit;
    List<Follow> page = hasNext ? follows.subList(0, limit) : follows;
    String nextCursor = null;
    if (hasNext) {
      Follow last = page.getLast();
      nextCursor = new CreatedAtIdCursor(last.getCreatedAt(), user.apply(last).getId()).encode();
    }
    // 一覧のユーザと見ている人との関係は、ユーザ id でまとめて 1 本の SQL で取る
    List<UserListItem> items =
        userListAssembler.toItems(page.stream().map(user).toList(), viewerId);
    return new PageResponse<>(items, nextCursor);
  }

  /** 相手のユーザ。いなければ 404、自分自身なら 400（F10 6章の順）。 */
  private User findOther(long viewerId, String username) {
    User target = userService.findByUsername(username);
    if (target.getId() == viewerId) {
      throw new ApiException(ErrorCode.CANNOT_FOLLOW_SELF);
    }
    return target;
  }

  private FollowStatusResponse status(long viewerId, User target, boolean following) {
    return new FollowStatusResponse(
        target.getUsername(),
        following,
        followRepository.existsByIds(target.getId(), viewerId),
        followRepository.countFollowers(target.getId()));
  }
}
