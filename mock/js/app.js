/* ルーター・共通レイアウト・トースト・モーダル・クリック処理 */
(function () {
  'use strict';

  const e = U.escapeHtml;
  const $ = (sel, root = document) => root.querySelector(sel);
  const appEl = document.getElementById('app');
  const modalRoot = document.getElementById('modal-root');
  const toastRoot = document.getElementById('toast-root');

  let routeToken = 0;
  let leaveHandlers = [];

  // ---------- レイアウト ----------

  function setPage(html) {
    appEl.innerHTML = html;
  }

  /** ログイン後の共通レイアウト（PC：左サイドメニュー／スマホ：下部タブバー） */
  function setLayout(active, mainHtml) {
    const me = API.me();
    appEl.innerHTML = `
      <div class="layout">
        <aside class="sidebar">
          <a class="logo" href="#/">RaiseTimeLine</a>
          <a class="nav-item ${active === 'home' ? 'active' : ''}" href="#/"><span class="ico">🏠</span>ホーム</a>
          <a class="nav-item ${active === 'search' ? 'active' : ''}" href="#/search"><span class="ico">🔍</span>検索</a>
          <a class="nav-item ${active === 'profile' ? 'active' : ''}" href="#/users/${e(me.username)}"><span class="ico">👤</span>プロフィール</a>
          <button class="nav-item" data-action="logout"><span class="ico">↩</span>ログアウト</button>
          <div style="margin-top:auto">
            <label class="reset" style="display:flex;gap:6px;align-items:center;cursor:pointer" title="いいね・フォローなどが失敗したときに元へ戻る動き（楽観的更新）を試せます">
              <input type="checkbox" data-action="simulate-error" ${API.settings.simulateError ? 'checked' : ''}> 通信エラーを試す
            </label>
            <button class="reset" data-action="reset">モックのデータをリセット</button>
            <a class="me" href="#/users/${e(me.username)}">
              ${C.UserAvatar(me, 40, false)}
              <span style="min-width:0"><b>${e(me.displayName)}</b><br><span style="color:var(--c-sub)">@${e(me.username)}</span></span>
            </a>
          </div>
        </aside>
        <main class="main">${mainHtml}</main>
        <div class="side-space"></div>
        <nav class="bottom-bar">
          <a class="${active === 'home' ? 'active' : ''}" href="#/"><span class="ico">🏠</span>ホーム</a>
          <a class="${active === 'search' ? 'active' : ''}" href="#/search"><span class="ico">🔍</span>検索</a>
          <a class="${active === 'profile' ? 'active' : ''}" href="#/users/${e(me.username)}"><span class="ico">👤</span>プロフィール</a>
        </nav>
      </div>`;
  }

  // ---------- トースト ----------

  function toast(message, type = 'info') {
    const el = document.createElement('div');
    el.className = `toast ${type === 'error' ? 'error' : ''}`;
    el.textContent = message;
    toastRoot.appendChild(el);
    setTimeout(() => el.remove(), 3000);
  }

  // ---------- モーダル ----------

  function openModal(html, { className = '' } = {}) {
    modalRoot.innerHTML = `<div class="modal-backdrop ${className}">${html}</div>`;
    const backdrop = modalRoot.firstElementChild;
    backdrop.addEventListener('click', (ev) => {
      if (ev.target === backdrop || ev.target.closest('[data-close]')) closeModal();
    });
    return backdrop;
  }

  function closeModal() { modalRoot.innerHTML = ''; }

  document.addEventListener('keydown', (ev) => {
    if (ev.key === 'Escape') { closeModal(); closeMenus(); }
  });

  /** 確認ダイアログ（削除確認など） */
  function confirmDialog({ title, message, okLabel = '削除する', danger = true }) {
    return new Promise((resolve) => {
      const el = openModal(`
        <div class="modal dialog" role="alertdialog" aria-modal="true">
          <h3>${e(title)}</h3>
          <p>${e(message)}</p>
          <button class="btn btn-block ${danger ? 'btn-danger' : ''}" data-ok>${e(okLabel)}</button>
          <button class="btn btn-block btn-outline" data-close>キャンセル</button>
        </div>`);
      $('[data-ok]', el).onclick = () => { closeModal(); resolve(true); };
      el.addEventListener('click', (ev) => {
        if (ev.target === el || ev.target.closest('[data-close]')) resolve(false);
      });
    });
  }

  /** 画像の拡大表示（F04） */
  function openImage(src) {
    openModal(`<button class="close" data-close aria-label="閉じる">×</button><img src="${e(src)}" alt="拡大画像">`, { className: 'lightbox' });
  }

  /** 投稿編集モーダル（F05：本文のみ編集可） */
  function openEditPost(postId) {
    const card = $(`[data-post="${postId}"]`);
    API.getPost(postId).then((post) => {
      const el = openModal(`
        <form class="modal" id="edit-form">
          <div class="modal-head">
            <button type="button" class="icon-btn" data-close aria-label="閉じる">×</button>
            <h3>投稿を編集</h3>
          </div>
          <div class="modal-body">
            <textarea id="edit-text" aria-label="本文">${e(post.content)}</textarea>
            ${post.images.length ? `<p style="font-size:13px;color:var(--c-sub);margin:4px 0">※ 画像は変更できません（${post.images.length}枚添付）</p>` : ''}
            <div class="field-error" id="edit-error"></div>
            <div class="modal-foot">
              <span id="edit-counter"></span>
              <button type="button" class="btn btn-outline" data-close>キャンセル</button>
              <button type="submit" class="btn btn-primary" id="edit-save">保存</button>
            </div>
          </div>
        </form>`);
      const text = $('#edit-text', el);
      const save = $('#edit-save', el);
      const update = () => {
        const len = U.cpLength(text.value.trim());
        const remaining = 280 - len;
        $('#edit-counter', el).innerHTML = `<span class="counter ${remaining < 0 ? 'over' : remaining <= 20 ? 'warn' : ''}">残り ${remaining} 文字</span>`;
        save.disabled = remaining < 0 || (len === 0 && post.images.length === 0);
      };
      text.addEventListener('input', update);
      update();
      text.focus();
      $('#edit-form', el).onsubmit = async (ev) => {
        ev.preventDefault();
        save.disabled = true;
        try {
          const updated = await API.updatePost(postId, text.value);
          document.querySelectorAll(`[data-post="${postId}"]`).forEach((c) => {
            c.outerHTML = C.PostCard(updated, { detail: c.classList.contains('detail') });
          });
          closeModal();
          toast('投稿を更新しました');
        } catch (err) {
          $('#edit-error', el).textContent = err.message;
          save.disabled = false;
        }
      };
    }).catch((err) => toast(err.message, 'error'));
    return card;
  }

  async function deletePost(postId) {
    const ok = await confirmDialog({ title: 'この投稿を削除しますか？', message: '削除すると元に戻せません。タイムライン・プロフィール・投稿詳細から表示されなくなります。' });
    if (!ok) return;
    try {
      await API.deletePost(postId);
      toast('投稿を削除しました');
      if (location.hash.startsWith(`#/posts/${postId}`)) { navigate('#/'); return; }
      document.querySelectorAll(`[data-post="${postId}"]`).forEach((c) => c.remove());
      const pc = $('[data-post-count]');
      if (pc) pc.textContent = U.formatCount(Math.max(0, Number(pc.textContent) - 1));
    } catch (err) {
      toast(err.message, 'error');
    }
  }

  async function deleteComment(commentId, postId) {
    const ok = await confirmDialog({ title: 'このコメントを削除しますか？', message: '削除すると元に戻せません。' });
    if (!ok) return;
    try {
      await API.deleteComment(commentId);
      const row = $(`[data-comment="${commentId}"]`);
      if (row) row.remove();
      document.querySelectorAll(`[data-comment-count-for="${postId}"]`).forEach((el) => {
        el.textContent = U.formatCount(Math.max(0, Number(el.textContent) - 1));
      });
      if (!document.querySelector('[data-comment]')) {
        $('#comments').innerHTML = '<div class="empty">まだコメントはありません。最初のコメントをしてみましょう</div>';
      }
      toast('コメントを削除しました');
    } catch (err) {
      toast(err.message, 'error');
    }
  }

  // ---------- 「…」メニュー ----------

  function closeMenus() {
    document.querySelectorAll('.dropdown').forEach((d) => d.remove());
  }

  function toggleMenu(btn, postId) {
    const wrap = btn.parentElement;
    const open = wrap.querySelector('.dropdown');
    closeMenus();
    if (open) return;
    wrap.insertAdjacentHTML('beforeend', `
      <div class="dropdown" role="menu">
        <button data-action="edit-post" data-post-id="${postId}" role="menuitem">✏️ 編集</button>
        <button class="danger" data-action="delete-post" data-post-id="${postId}" role="menuitem">🗑 削除</button>
      </div>`);
  }

  // ---------- いいね（楽観的更新：NFR-41） ----------

  const likeBusy = new Set();

  function applyLike(postId, liked, count) {
    document.querySelectorAll(`[data-like-for="${postId}"]`).forEach((el) => {
      el.dataset.liked = String(liked);
      el.dataset.count = String(count);
      el.classList.toggle('liked', liked);
      const b = el.querySelector('button');
      b.textContent = liked ? '♥' : '♡';
      b.setAttribute('aria-pressed', String(liked));
      b.setAttribute('aria-label', liked ? 'いいねを取り消す' : 'いいねする');
      el.querySelector('.count').textContent = U.formatCount(count);
    });
    document.querySelectorAll(`[data-like-count-for="${postId}"]`).forEach((el) => { el.textContent = U.formatCount(count); });
  }

  async function toggleLike(postId) {
    if (likeBusy.has(postId)) return; // 連打で二重送信しない
    const el = $(`[data-like-for="${postId}"]`);
    const liked = el.dataset.liked === 'true';
    const count = Number(el.dataset.count);
    // 先に表示を切り替える
    applyLike(postId, !liked, count + (liked ? -1 : 1));
    if (!liked) {
      el.classList.remove('pop');
      void el.offsetWidth;
      el.classList.add('pop');
    }
    likeBusy.add(postId);
    try {
      const res = liked ? await API.unlike(postId) : await API.like(postId);
      applyLike(postId, res.likedByMe, res.likeCount); // サーバの値で確定
    } catch (err) {
      applyLike(postId, liked, count); // 失敗したら元に戻す
      toast(err.message, 'error');
    } finally {
      likeBusy.delete(postId);
    }
  }

  // ---------- フォロー（F10） ----------

  const followBusy = new Set();

  function applyFollow(username, following) {
    document.querySelectorAll(`[data-action="follow"][data-username="${CSS.escape(username)}"]`).forEach((b) => {
      const followedBy = b.dataset.followedBy === 'true';
      const size = b.classList.contains('btn-sm') ? 'sm' : '';
      b.outerHTML = C.FollowButton({ username, isMe: false, isFollowing: following, isFollowedBy: followedBy }, size);
    });
  }

  async function toggleFollow(btn) {
    const username = btn.dataset.username;
    if (followBusy.has(username)) return;
    const following = btn.dataset.following === 'true';
    const countEl = $(`[data-follower-count="${CSS.escape(username)}"]`);
    const before = countEl ? Number(countEl.textContent) : null;
    applyFollow(username, !following);
    if (countEl) countEl.textContent = U.formatCount(before + (following ? -1 : 1));
    followBusy.add(username);
    try {
      if (following) await API.unfollow(username); else await API.follow(username);
      toast(following ? `@${username} のフォローを解除しました` : `@${username} をフォローしました`);
    } catch (err) {
      applyFollow(username, following);
      if (countEl) countEl.textContent = U.formatCount(before);
      toast(err.message, 'error');
    } finally {
      followBusy.delete(username);
    }
  }

  // ---------- クリックをまとめて処理 ----------

  document.addEventListener('click', (ev) => {
    const actionEl = ev.target.closest('[data-action]');
    if (!ev.target.closest('.menu-wrap')) closeMenus();

    if (actionEl) {
      const action = actionEl.dataset.action;
      const postId = Number(actionEl.dataset.postId);
      switch (action) {
        case 'like': ev.preventDefault(); toggleLike(postId); return;
        case 'post-menu': ev.preventDefault(); toggleMenu(actionEl, postId); return;
        case 'edit-post': closeMenus(); openEditPost(postId); return;
        case 'delete-post': closeMenus(); deletePost(postId); return;
        case 'delete-comment': deleteComment(Number(actionEl.dataset.commentId), postId); return;
        case 'open-image': ev.preventDefault(); openImage(actionEl.dataset.src); return;
        case 'follow': ev.preventDefault(); toggleFollow(actionEl); return;
        case 'focus-comment': { const t = $('#comment-text'); if (t) t.focus(); return; }
        case 'back': history.length > 1 ? history.back() : navigate('#/'); return;
        case 'logout':
          API.logout();
          toast('ログアウトしました');
          navigate('#/login');
          return;
        case 'reset':
          if (window.confirm('モックのデータを初期状態に戻しますか？（ログアウトします）')) {
            API.reset();
            API.logout();
            navigate('#/login');
            toast('データをリセットしました');
          }
          return;
        case 'simulate-error':
          API.settings.simulateError = actionEl.checked;
          toast(actionEl.checked ? '通信エラーを発生させます（いいね・フォローなどが失敗します）' : '通信エラーをオフにしました');
          return;
        default:
      }
    }

    // リンク・ボタン以外のカード部分を押したら遷移（投稿カード → S04、ユーザ行 → S05）
    if (ev.target.closest('a, button, input, textarea, label, [data-stop]')) return;
    const card = ev.target.closest('[data-href]');
    if (card && !window.getSelection().toString()) navigate(card.dataset.href);
  });

  // ---------- ルーター ----------

  function navigate(hash) {
    if (location.hash === hash) render();
    else location.hash = hash;
  }

  function parseHash() {
    const raw = location.hash.replace(/^#/, '') || '/';
    const [path, qs] = raw.split('?');
    return { path: path.replace(/\/+$/, '') || '/', query: new URLSearchParams(qs || '') };
  }

  function render() {
    leaveHandlers.forEach((fn) => fn());
    leaveHandlers = [];
    closeModal();
    const token = ++routeToken;
    const { path, query } = parseHash();
    const loggedIn = !!API.me();
    let m;

    if (path === '/login' || path === '/signup') {
      if (loggedIn) return navigate('#/');
      return path === '/login' ? Views.login() : Views.signup();
    }
    // 未ログインはログイン画面へ（NFR-02）
    if (!loggedIn) return navigate('#/login');

    window.scrollTo(0, 0);
    if (path === '/') return Views.timeline(query, token);
    if ((m = path.match(/^\/posts\/(\d+)$/))) return Views.postDetail(Number(m[1]), token);
    if ((m = path.match(/^\/posts\/(\d+)\/likes$/))) return Views.likers(Number(m[1]), token);
    if (path === '/settings/profile') return Views.profileEdit(token);
    if (path === '/search') return Views.search(query, token);
    if ((m = path.match(/^\/users\/([^/]+)$/))) return Views.profile(decodeURIComponent(m[1]), token);
    if ((m = path.match(/^\/users\/([^/]+)\/(following|followers)$/))) return Views.followList(decodeURIComponent(m[1]), m[2], token);
    return Views.notFound('お探しのページは存在しません');
  }

  window.App = {
    setPage, setLayout, toast, navigate, rerender: render,
    isCurrent: (token) => token === routeToken,
    onLeave: (fn) => leaveHandlers.push(fn),
  };

  window.addEventListener('hashchange', render);
  render();
})();
