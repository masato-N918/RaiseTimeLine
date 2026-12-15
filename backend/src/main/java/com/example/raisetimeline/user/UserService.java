package com.example.raisetimeline.user;

import com.example.raisetimeline.common.ApiException;
import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.dto.PageResponse;
import com.example.raisetimeline.post.PostRepository;
import com.example.raisetimeline.post.PostService;
import com.example.raisetimeline.post.dto.PostResponse;
import com.example.raisetimeline.user.dto.ProfileResponse;
import com.example.raisetimeline.user.dto.UpdateProfileRequest;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** プロフィールの表示・編集と、ユーザの投稿一覧（F09）。 */
@Service
public class UserService {

  private final UserRepository userRepository;
  private final PostRepository postRepository;
  private final PostService postService;

  public UserService(
      UserRepository userRepository, PostRepository postRepository, PostService postService) {
    this.userRepository = userRepository;
    this.postRepository = postRepository;
    this.postService = postService;
  }

  /** プロフィール。ログインしていれば誰のものでも見られる（F09 5章）。 */
  @Transactional(readOnly = true)
  public ProfileResponse getProfile(long viewerId, String username) {
    return toProfile(findByUsername(username), viewerId);
  }

  /** 自分の表示名・自己紹介を変える。対象は常にトークンのユーザで、他人は指定できない（NFR-03）。 */
  @Transactional
  public ProfileResponse updateMe(long userId, UpdateProfileRequest request) {
    // トークンは有効でもユーザが存在しない場合は、未認証として扱う（AuthService#me と同じ）
    User user =
        userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    user.updateProfile(request.displayName(), request.bio());
    userRepository.flush();
    return toProfile(user, userId);
  }

  /** そのユーザの投稿（新しい順）。タイムラインと同じ形・同じページング（F09 5章）。 */
  @Transactional(readOnly = true)
  public PageResponse<PostResponse> posts(long viewerId, String username, Long cursor, int limit) {
    User author = findByUsername(username);
    return postService.postsByAuthor(viewerId, author.getId(), cursor, limit);
  }

  private ProfileResponse toProfile(User user, long viewerId) {
    return ProfileResponse.of(user, postRepository.countActiveByAuthor(user.getId()), viewerId);
  }

  /** username は小文字で保存しているので、小文字にそろえて探す。 */
  private User findByUsername(String username) {
    return userRepository
        .findByUsername(username.toLowerCase(Locale.ROOT))
        .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
  }
}
