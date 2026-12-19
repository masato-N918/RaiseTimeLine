package com.example.raisetimeline.user;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.follow.FollowRepository;
import com.example.raisetimeline.image.ImagePolicy;
import com.example.raisetimeline.image.ImageProcessor;
import com.example.raisetimeline.image.ProcessedImage;
import com.example.raisetimeline.post.PostRepository;
import com.example.raisetimeline.post.PostService;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.storage.ImageStorage;
import com.example.raisetimeline.user.dto.AvatarResponse;
import com.example.raisetimeline.user.dto.ProfileResponse;
import com.example.raisetimeline.user.dto.UpdateProfileRequest;
import com.example.raisetimeline.user.dto.UserListItem;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** プロフィールの表示・編集と、ユーザの投稿一覧（F09）、ユーザ検索（F12）。 */
@Service
public class UserService {

  private final UserRepository userRepository;
  private final PostRepository postRepository;
  private final PostService postService;
  private final FollowRepository followRepository;
  private final ImageProcessor imageProcessor;
  private final ImageStorage imageStorage;
  private final UserListAssembler userListAssembler;

  public UserService(
      UserRepository userRepository,
      PostRepository postRepository,
      PostService postService,
      FollowRepository followRepository,
      ImageProcessor imageProcessor,
      ImageStorage imageStorage,
      UserListAssembler userListAssembler) {
    this.userRepository = userRepository;
    this.postRepository = postRepository;
    this.postService = postService;
    this.followRepository = followRepository;
    this.imageProcessor = imageProcessor;
    this.imageStorage = imageStorage;
    this.userListAssembler = userListAssembler;
  }

  /** プロフィール。ログインしていれば誰のものでも見られる（F09 5章）。 */
  @Transactional(readOnly = true)
  public ProfileResponse getProfile(long viewerId, String username) {
    return toProfile(findByUsername(username), viewerId);
  }

  /** 自分の表示名・自己紹介を変える。対象は常にトークンのユーザで、他人は指定できない（NFR-03）。 */
  @Transactional
  public ProfileResponse updateMe(long userId, UpdateProfileRequest request) {
    User user = findMe(userId);
    user.updateProfile(request.displayName(), request.bio());
    userRepository.flush();
    return toProfile(user, userId);
  }

  /**
   * 自分のアイコンを変える（A53）。画像を検証して EXIF を消し、新しいキーで保存してから DB を更新する。
   *
   * <p>古い画像はコミットが成功してから消す（DB の更新に失敗しても古いアイコンが壊れない）。DB の更新に失敗したら、先に保存した新しい画像を消す（F04 5章・F09 5章）。
   */
  @Transactional
  public AvatarResponse changeAvatar(long userId, byte[] file) {
    User user = findMe(userId);
    ProcessedImage image = imageProcessor.process(file, ImagePolicy.AVATAR);
    // 推測されにくいキーにする。元のファイル名は使わない
    String newKey =
        "avatars/%d/%s.%s".formatted(userId, UUID.randomUUID(), image.format().extension());
    imageStorage.put(newKey, image.data(), image.format().contentType());
    replaceAvatar(user, newKey);
    return new AvatarResponse(imageStorage.urlFor(newKey));
  }

  /** 自分のアイコンを既定に戻す（A54）。未設定でも 204（冪等）。 */
  @Transactional
  public void deleteAvatar(long userId) {
    replaceAvatar(findMe(userId), null);
  }

  private void replaceAvatar(User user, String newKey) {
    String oldKey = user.getAvatarKey();
    user.changeAvatar(newKey);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            String unused = status == STATUS_COMMITTED ? oldKey : newKey;
            if (unused != null) {
              imageStorage.delete(unused);
            }
          }
        });
  }

  /** そのユーザの投稿（新しい順）。タイムラインと同じ形・同じページング（F09 5章）。 */
  @Transactional(readOnly = true)
  public PageResponse<PostResponse> posts(long viewerId, String username, Long cursor, int limit) {
    User author = findByUsername(username);
    return postService.postsByAuthor(viewerId, author.getId(), cursor, limit);
  }

  /**
   * ユーザ検索（F12）。username・表示名の部分一致で、「username 完全一致 → 前方一致 → その他」、同じ順位は username の昇順。
   * 自分も結果に含める。フォロー関係は結果のユーザ id でまとめて 1 本の SQL で取る（N+1 を避ける）。
   */
  @Transactional(readOnly = true)
  public PageResponse<UserListItem> search(long viewerId, String q, String cursor, int limit) {
    UserSearchKeyword keyword = UserSearchKeyword.parse(q);
    String pattern = keyword.likeEscaped();
    List<User> users;
    if (cursor == null) {
      users = userRepository.searchFirst(keyword.value(), pattern, limit + 1);
    } else {
      UserSearchCursor c = UserSearchCursor.decode(cursor);
      users =
          userRepository.searchAfter(keyword.value(), pattern, c.rank(), c.username(), limit + 1);
    }
    boolean hasNext = users.size() > limit;
    List<User> page = hasNext ? users.subList(0, limit) : users;
    String nextCursor = null;
    if (hasNext) {
      User last = page.getLast();
      nextCursor =
          new UserSearchCursor(keyword.rankOf(last.getUsername()), last.getUsername()).encode();
    }
    return new PageResponse<>(userListAssembler.toItems(page, viewerId), nextCursor);
  }

  private ProfileResponse toProfile(User user, long viewerId) {
    long postCount = postRepository.countActiveByAuthor(user.getId());
    return ProfileResponse.of(
        user,
        postCount,
        followRepository.findProfileStats(user.getId(), viewerId),
        viewerId,
        imageStorage);
  }

  /** トークンは有効でもユーザが存在しない場合は、未認証として扱う（AuthService#me と同じ）。 */
  private User findMe(long userId) {
    return userRepository
        .findById(userId)
        .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
  }

  /** username は小文字で保存しているので、小文字にそろえて探す。無ければ 404 USER_NOT_FOUND。 */
  public User findByUsername(String username) {
    return userRepository
        .findByUsername(username.toLowerCase(Locale.ROOT))
        .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
  }
}
