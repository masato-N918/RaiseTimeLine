/*
 * 共通コンポーネント（docs/03_screens.md「5. 共通コンポーネント」に対応）。
 * React の代わりに HTML 文字列を返す関数として作り、クリックなどは app.js でまとめて受け取る
 * （data-action 属性で何をするかを指定する）。
 */
(function () {
  'use strict';

  const e = U.escapeHtml;

  /** UserAvatar：アイコン。未設定なら頭文字の既定アイコン。押すと S05 へ（F11） */
  function UserAvatar(user, size = 40, link = true) {
    const inner = user.avatarUrl
      ? `<img class="avatar avatar-${size}" src="${e(user.avatarUrl)}" alt="">`
      : `<span class="avatar avatar-${size}" style="background:${U.colorFor(user.username)}">${e(Array.from(user.displayName || '?')[0])}</span>`;
    return link ? `<a href="#/users/${e(user.username)}" data-stop aria-label="${e(user.displayName)}のプロフィール">${inner}</a>` : inner;
  }

  /** UserLink：表示名＋@username。押すと S05 へ（F11） */
  function UserLink(user) {
    return `<a class="name" href="#/users/${e(user.username)}" data-stop>${e(user.displayName)}</a>
      <a class="handle" href="#/users/${e(user.username)}" data-stop>@${e(user.username)}</a>`;
  }

  /** LikeButton：♡と件数。ボタンでいいね、件数で S09 へ（F07） */
  function LikeButton(post) {
    return `<span class="action like ${post.likedByMe ? 'liked' : ''}" data-like-for="${post.id}"
        data-liked="${post.likedByMe}" data-count="${post.likeCount}">
      <button class="icon-btn" data-action="like" data-post-id="${post.id}"
        aria-label="${post.likedByMe ? 'いいねを取り消す' : 'いいねする'}" aria-pressed="${post.likedByMe}">${post.likedByMe ? '♥' : '♡'}</button>
      <a class="count" href="#/posts/${post.id}/likes" data-stop title="いいねしたユーザ">${U.formatCount(post.likeCount)}</a>
    </span>`;
  }

  /** PostCard：投稿1件（S03, S04, S05 で共通） */
  function PostCard(post, opts = {}) {
    const me = API.me();
    const isMine = me && me.id === post.author.id;
    const detail = !!opts.detail;
    const n = post.images.length;
    const images = n
      ? `<div class="post-images n${n}">${post.images.map((src) =>
          `<img src="${e(src)}" alt="添付画像" data-action="open-image" data-src="${e(src)}" loading="lazy">`).join('')}</div>`
      : '';
    const menu = isMine
      ? `<div class="menu-wrap">
          <button class="icon-btn" data-action="post-menu" data-post-id="${post.id}" aria-label="メニュー">…</button>
        </div>`
      : '';
    const time = detail ? '' : `<span>·</span><a href="#/posts/${post.id}" data-stop title="${U.formatDetail(post.createdAt)}">${U.formatRelative(post.createdAt)}</a>`;
    const edited = post.editedAt ? `<span>·</span><span class="edited">編集済み</span>` : '';

    const footer = detail
      ? `<div class="post-detail-time">${U.formatDetail(post.createdAt)}</div>
         <div class="post-stats">
           <span><b data-comment-count-for="${post.id}">${U.formatCount(post.commentCount)}</b> 件のコメント</span>
           <a href="#/posts/${post.id}/likes"><b data-like-count-for="${post.id}">${U.formatCount(post.likeCount)}</b> 件のいいね</a>
         </div>
         <div class="post-actions" style="padding-top:6px">
           <span class="action"><button class="icon-btn" data-action="focus-comment" aria-label="コメントする">💬</button></span>
           ${LikeButton(post)}
         </div>`
      : `<div class="post-actions">
           <span class="action">
             <a class="icon-btn" href="#/posts/${post.id}" data-stop aria-label="コメント">💬</a>
             <a class="count" href="#/posts/${post.id}" data-stop>${U.formatCount(post.commentCount)}</a>
           </span>
           ${LikeButton(post)}
         </div>`;

    return `<article class="post ${detail ? 'detail' : ''}" data-post="${post.id}" ${detail ? '' : `data-href="#/posts/${post.id}"`}>
      ${UserAvatar(post.author)}
      <div class="post-main">
        <div class="post-head">${UserLink(post.author)}${time}${edited}${menu}</div>
        ${post.content ? `<div class="post-body">${U.formatBody(post.content)}</div>` : ''}
        ${images}
        ${footer}
      </div>
    </article>`;
  }

  /** FollowButton：フォロー状態に応じたボタン（F10）。自分なら何も出さない */
  function FollowButton(user, size = '') {
    if (user.isMe) return '';
    const cls = size ? ` btn-${size}` : '';
    if (user.isFollowing) {
      return `<button class="btn btn-outline btn-following${cls}" data-action="follow" data-username="${e(user.username)}"
        data-following="true" data-followed-by="${user.isFollowedBy}" data-stop>
        <span class="default">フォロー中</span><span class="on-hover">フォロー解除</span></button>`;
    }
    return `<button class="btn${cls}" data-action="follow" data-username="${e(user.username)}"
      data-following="false" data-followed-by="${user.isFollowedBy}" data-stop>${user.isFollowedBy ? 'フォローバック' : 'フォローする'}</button>`;
  }

  const FollowedByBadge = (user) => (user.isFollowedBy && !user.isMe ? '<span class="badge">フォローされています</span>' : '');

  /** UserListItem：ユーザ一覧の1行（S07, S08, S09） */
  function UserListItem(user) {
    return `<div class="user-row" data-href="#/users/${e(user.username)}">
      ${UserAvatar(user)}
      <div class="info">
        <div class="top">
          <div style="min-width:0">
            <a class="name" href="#/users/${e(user.username)}" data-stop>${e(user.displayName)}</a>
            <div class="handle">@${e(user.username)} ${FollowedByBadge(user)}</div>
          </div>
          ${user.isMe ? '<span class="self">あなた</span>' : FollowButton(user, 'sm')}
        </div>
        ${user.bio ? `<div class="bio">${e(user.bio)}</div>` : ''}
      </div>
    </div>`;
  }

  /** スケルトン（読み込み中の表示） */
  function Skeleton(count = 3) {
    return Array.from({ length: count }, () => `
      <div class="skeleton">
        <div class="sk sk-avatar"></div>
        <div class="sk-lines">
          <div class="sk sk-line" style="width:40%"></div>
          <div class="sk sk-line" style="width:90%"></div>
          <div class="sk sk-line" style="width:70%"></div>
        </div>
      </div>`).join('');
  }

  /** ページ上部のヘッダ */
  function PageHeader(title, { back = false, sub = '' } = {}) {
    return `<div class="page-header">
      ${back ? '<button class="icon-btn back" data-action="back" aria-label="戻る">←</button>' : ''}
      <div><h2>${e(title)}</h2>${sub ? `<div class="sub">${e(sub)}</div>` : ''}</div>
    </div>`;
  }

  window.C = { UserAvatar, UserLink, LikeButton, PostCard, FollowButton, FollowedByBadge, UserListItem, Skeleton, PageHeader };
})();
