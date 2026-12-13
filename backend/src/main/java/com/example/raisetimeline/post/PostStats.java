package com.example.raisetimeline.post;

/** 投稿 1 件分のいいね数・コメント数・いいね済みかどうか（{@link PostRepository#findStats} の結果）。 */
public interface PostStats {

  long getPostId();

  long getLikeCount();

  long getCommentCount();

  boolean getLikedByMe();
}
