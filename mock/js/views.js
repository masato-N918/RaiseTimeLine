/* 画面（S01〜S10）の描画。画面一覧は docs/03_screens.md を参照 */
(function () {
  'use strict';

  const e = U.escapeHtml;
  const $ = (sel, root = document) => root.querySelector(sel);

  // ---------- 共通：無限スクロール（InfiniteList） ----------

  /**
   * カーソル方式で 20 件ずつ読み込み、下端に来たら続きを読む（NFR-10）。
   * fetchPage(cursor) は { items, nextCursor } を返す。
   */
  function mountInfinite(container, { fetchPage, renderItem, empty, token }) {
    container.innerHTML = `<div class="list"></div><div class="sentinel"></div>`;
    const list = $('.list', container);
    const sentinel = $('.sentinel', container);
    let cursor = null;
    let loading = false;
    let done = false;
    let count = 0;
    let failed = false;

    async function loadMore() {
      if (loading || done) return;
      loading = true;
      failed = false;
      sentinel.innerHTML = C.Skeleton(count ? 2 : 4);
      try {
        const page = await fetchPage(cursor);
        if (!App.isCurrent(token)) return;
        list.insertAdjacentHTML('beforeend', page.items.map(renderItem).join(''));
        count += page.items.length;
        cursor = page.nextCursor;
        done = !cursor;
        if (!count) sentinel.innerHTML = empty;
        else if (done) sentinel.innerHTML = '<div class="end-of-list">これ以上はありません</div>';
        else sentinel.innerHTML = '';
      } catch (err) {
        if (!App.isCurrent(token)) return;
        failed = true;
        sentinel.innerHTML = `<div class="end-of-list">読み込みに失敗しました <button class="btn btn-outline btn-sm" data-retry>再読み込み</button></div>`;
        $('[data-retry]', sentinel).onclick = () => loadMore();
        App.toast(err.message, 'error');
      } finally {
        loading = false;
        // 画面が長くならない場合も続きを読めるよう、もう一度チェック
        if (!done && !failed && App.isCurrent(token) && isVisible(sentinel)) setTimeout(loadMore, 0);
      }
    }

    const io = new IntersectionObserver((entries) => {
      if (entries.some((x) => x.isIntersecting)) loadMore();
    }, { rootMargin: '200px' });
    io.observe(sentinel);
    App.onLeave(() => io.disconnect());
    loadMore();
    return { list, prepend(html) { list.insertAdjacentHTML('afterbegin', html); count++; if (count === 1) sentinel.innerHTML = ''; } };
  }

  function isVisible(el) {
    const r = el.getBoundingClientRect();
    return r.top < window.innerHeight + 200;
  }

  function showFieldErrors(form, fields) {
    form.querySelectorAll('.field').forEach((f) => {
      const name = f.dataset.field;
      const msg = fields[name];
      f.classList.toggle('has-error', !!msg);
      const box = $('.field-error', f);
      if (box) box.textContent = msg || '';
    });
  }

  function counterHtml(remaining, warnAt = 20) {
    const cls = remaining < 0 ? 'over' : remaining <= warnAt ? 'warn' : '';
    return `<span class="counter ${cls}">残り ${remaining} 文字</span>`;
  }

  // ---------- S01 ログイン ----------

  function login() {
    App.setPage(`
      <div class="auth-wrap">
        <form class="auth-card" id="login-form" novalidate>
          <h1>RaiseTimeLine</h1>
          <p class="lead">ログインしてタイムラインを見よう</p>
          <div class="form-error hidden" id="login-error"></div>
          <div class="field" data-field="email">
            <label for="email">メールアドレス</label>
            <input class="input" id="email" type="email" autocomplete="email" required>
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="password">
            <label for="password">パスワード</label>
            <div class="input-prefix">
              <input class="input" id="password" type="password" autocomplete="current-password" required>
              <button type="button" class="icon-btn" data-toggle-pw aria-label="パスワードを表示">👁</button>
            </div>
            <div class="field-error"></div>
          </div>
          <button class="btn btn-primary btn-block" type="submit">ログイン</button>
          <p class="auth-foot">アカウントをお持ちでない方<br><a class="link" href="#/signup">→ アカウントを作成</a></p>
          <div class="demo-hint">
            モック用アカウント（パスワードはすべて <code>password123</code>）<br>
            <code>taro@example.com</code>（たろう） / <code>hanako@example.com</code>（はなこ）<br>
            <button type="button" class="btn btn-outline btn-sm" style="margin-top:6px" data-fill>たろうで入力する</button>
          </div>
        </form>
      </div>`);

    const form = $('#login-form');
    const pw = $('#password');
    $('[data-toggle-pw]').onclick = () => { pw.type = pw.type === 'password' ? 'text' : 'password'; };
    $('[data-fill]').onclick = () => { $('#email').value = 'taro@example.com'; pw.value = 'password123'; };

    form.onsubmit = async (ev) => {
      ev.preventDefault();
      const email = $('#email').value.trim();
      const password = pw.value;
      const fields = {};
      if (!email) fields.email = 'メールアドレスを入力してください';
      if (!password) fields.password = 'パスワードを入力してください';
      showFieldErrors(form, fields);
      $('#login-error').classList.add('hidden');
      if (Object.keys(fields).length) return;

      const btn = form.querySelector('[type=submit]');
      btn.disabled = true; // 送信中は押せない
      btn.textContent = 'ログイン中…';
      try {
        await API.login(email, password);
        App.toast('ログインしました');
        App.navigate('#/');
      } catch (err) {
        $('#login-error').textContent = err.message;
        $('#login-error').classList.remove('hidden');
        btn.disabled = false;
        btn.textContent = 'ログイン';
      }
    };
  }

  // ---------- S02 新規登録 ----------

  function signup() {
    App.setPage(`
      <div class="auth-wrap">
        <form class="auth-card" id="signup-form" novalidate>
          <h1>アカウントを作成</h1>
          <p class="lead">RaiseTimeLine をはじめよう</p>
          <div class="field" data-field="username">
            <label for="username">ユーザID <span class="hint">（3〜15文字・半角英数字と_／登録後は変更できません）</span></label>
            <div class="input-prefix"><span>@</span><input class="input" id="username" autocomplete="username" maxlength="30"></div>
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="displayName">
            <label for="displayName">表示名 <span class="hint">（1〜50文字）</span></label>
            <input class="input" id="displayName">
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="email">
            <label for="email">メールアドレス</label>
            <input class="input" id="email" type="email" autocomplete="email">
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="password">
            <label for="password">パスワード <span class="hint">（8文字以上・英字と数字を含む）</span></label>
            <input class="input" id="password" type="password" autocomplete="new-password">
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="passwordConfirm">
            <label for="passwordConfirm">パスワード（確認）</label>
            <input class="input" id="passwordConfirm" type="password" autocomplete="new-password">
            <div class="field-error"></div>
          </div>
          <button class="btn btn-primary btn-block" type="submit">登録する</button>
          <p class="auth-foot"><a class="link" href="#/login">→ ログインはこちら</a></p>
        </form>
      </div>`);

    const form = $('#signup-form');
    const values = () => ({
      username: $('#username').value,
      displayName: $('#displayName').value,
      email: $('#email').value,
      password: $('#password').value,
      passwordConfirm: $('#passwordConfirm').value,
    });
    const check = (v) => {
      const { fields } = API.validateRegister(v);
      if (!v.passwordConfirm || v.password !== v.passwordConfirm) fields.passwordConfirm = 'パスワードが一致しません';
      return fields;
    };

    // 一度触った項目は入力のたびにチェックする
    const touched = new Set();
    form.addEventListener('input', (ev) => {
      const f = ev.target.closest('.field');
      if (f) touched.add(f.dataset.field);
      const all = check(values());
      const shown = {};
      touched.forEach((k) => { if (all[k]) shown[k] = all[k]; });
      showFieldErrors(form, shown);
    });

    form.onsubmit = async (ev) => {
      ev.preventDefault();
      const v = values();
      const fields = check(v);
      showFieldErrors(form, fields);
      if (Object.keys(fields).length) return;
      const btn = form.querySelector('[type=submit]');
      btn.disabled = true;
      btn.textContent = '登録中…';
      try {
        await API.register(v);
        App.toast('アカウントを作成しました');
        App.navigate('#/');
      } catch (err) {
        showFieldErrors(form, err.fields || {});
        if (!err.fields) App.toast(err.message, 'error');
        btn.disabled = false;
        btn.textContent = '登録する';
      }
    };
  }

  // ---------- S03 タイムライン ----------

  function timeline(query, token) {
    const tab = query.get('tab') === 'following' ? 'following' : 'all';
    const me = API.me();
    App.setLayout('home', `
      ${C.PageHeader('ホーム')}
      <form class="composer" id="composer">
        ${C.UserAvatar(me)}
        <div class="composer-body">
          <textarea id="composer-text" placeholder="いまどうしてる？" rows="2" aria-label="投稿本文"></textarea>
          <div class="preview-grid hidden" id="composer-previews"></div>
          <div class="field-error" id="composer-error"></div>
          <div class="composer-foot">
            <div>
              <input type="file" id="composer-file" accept="image/jpeg,image/png,image/gif,image/webp" multiple hidden>
              <button type="button" class="icon-btn" id="composer-pick" title="画像を追加（最大4枚）" aria-label="画像を追加">🖼</button>
            </div>
            <div class="right">
              <span id="composer-counter">${counterHtml(280)}</span>
              <button class="btn btn-primary" type="submit" id="composer-submit" disabled>投稿</button>
            </div>
          </div>
        </div>
      </form>
      <nav class="tabs">
        <a class="tab ${tab === 'all' ? 'active' : ''}" href="#/">すべて</a>
        <a class="tab ${tab === 'following' ? 'active' : ''}" href="#/?tab=following">フォロー中</a>
      </nav>
      <div id="timeline"></div>`);

    const emptyFollowing = API.followingCount() === 0
      ? `<div class="empty"><h3>まだ誰もフォローしていません</h3>ユーザをフォローするとここに投稿が表示されます<br><br><a class="btn btn-primary" href="#/">「すべて」を見る</a> <a class="btn btn-outline" href="#/search">ユーザを検索</a></div>`
      : `<div class="empty"><h3>投稿がありません</h3>フォロー中のユーザの投稿がここに表示されます</div>`;

    const feed = mountInfinite($('#timeline'), {
      token,
      fetchPage: (cursor) => API.timeline(tab, cursor),
      renderItem: (p) => C.PostCard(p),
      empty: tab === 'following' ? emptyFollowing : '<div class="empty"><h3>まだ投稿がありません</h3>最初の投稿をしてみましょう</div>',
    });

    setupComposer(feed);
  }

  /** PostComposer：投稿フォーム（F03 本文 280 文字、F04 画像 最大4枚） */
  function setupComposer(feed) {
    const form = $('#composer');
    const text = $('#composer-text');
    const fileInput = $('#composer-file');
    const previews = $('#composer-previews');
    const errorBox = $('#composer-error');
    const submit = $('#composer-submit');
    let images = [];
    let sending = false;

    const MAX_IMAGES = 4;
    const MAX_SIZE = 5 * 1024 * 1024;
    const TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp'];

    function update() {
      const len = U.cpLength(text.value.trim());
      const remaining = 280 - len;
      $('#composer-counter').innerHTML = counterHtml(remaining);
      submit.disabled = sending || remaining < 0 || (len === 0 && images.length === 0);
      text.style.height = 'auto';
      text.style.height = text.scrollHeight + 'px';
      previews.classList.toggle('hidden', images.length === 0);
      previews.innerHTML = images.map((src, i) => `
        <div class="preview-item"><img src="${e(src)}" alt="プレビュー${i + 1}">
          <button type="button" data-remove="${i}" aria-label="この画像を取り消す">×</button></div>`).join('');
      $('#composer-pick').disabled = images.length >= MAX_IMAGES;
    }

    text.addEventListener('input', () => { errorBox.textContent = ''; update(); });
    $('#composer-pick').onclick = () => fileInput.click();
    previews.onclick = (ev) => {
      const b = ev.target.closest('[data-remove]');
      if (!b) return;
      images.splice(Number(b.dataset.remove), 1);
      update();
    };

    fileInput.onchange = async () => {
      const files = Array.from(fileInput.files);
      fileInput.value = '';
      errorBox.textContent = '';
      if (images.length + files.length > MAX_IMAGES) { errorBox.textContent = '画像は4枚まで添付できます'; return; }
      for (const f of files) {
        if (!TYPES.includes(f.type)) { errorBox.textContent = 'JPEG・PNG・GIF・WebP の画像を選んでください'; return; }
        if (f.size > MAX_SIZE) { errorBox.textContent = '1枚5MB以下の画像を選んでください'; return; }
      }
      for (const f of files) images.push(await U.readFileAsDataURL(f));
      update();
    };

    form.onsubmit = async (ev) => {
      ev.preventDefault();
      if (submit.disabled) return;
      sending = true;
      submit.textContent = '投稿中…';
      update();
      try {
        const post = await API.createPost(text.value, images);
        feed.prepend(C.PostCard(post));
        text.value = '';
        images = [];
        App.toast('投稿しました');
      } catch (err) {
        App.toast(err.message, 'error');
      } finally {
        sending = false;
        submit.textContent = '投稿';
        update();
      }
    };
    update();
  }

  // ---------- S04 投稿詳細 ----------

  async function postDetail(id, token) {
    App.setLayout('', `${C.PageHeader('投稿', { back: true })}<div id="detail">${C.Skeleton(1)}</div>`);
    let post;
    try {
      post = await API.getPost(id);
    } catch (err) {
      if (!App.isCurrent(token)) return;
      return handleError(err);
    }
    if (!App.isCurrent(token)) return;
    const me = API.me();
    $('#detail').innerHTML = `
      ${C.PostCard(post, { detail: true })}
      <form class="comment-form" id="comment-form">
        ${C.UserAvatar(me)}
        <textarea id="comment-text" placeholder="コメントを入力" rows="1" aria-label="コメント"></textarea>
        <div class="right">
          <button class="btn btn-primary" type="submit" id="comment-submit" disabled>送信</button>
          <span id="comment-counter"></span>
        </div>
      </form>
      <div id="comments">${C.Skeleton(2)}</div>`;

    const form = $('#comment-form');
    const text = $('#comment-text');
    const submit = $('#comment-submit');
    let sending = false;
    const update = () => {
      const len = U.cpLength(text.value.trim());
      const remaining = 280 - len;
      $('#comment-counter').innerHTML = len ? counterHtml(remaining) : '';
      submit.disabled = sending || len < 1 || remaining < 0;
      text.style.height = 'auto';
      text.style.height = text.scrollHeight + 'px';
    };
    text.addEventListener('input', update);
    form.onsubmit = async (ev) => {
      ev.preventDefault();
      if (submit.disabled) return;
      sending = true; update();
      try {
        await API.addComment(id, text.value);
        text.value = '';
        await loadComments(id, token);
        App.toast('コメントしました');
      } catch (err) {
        App.toast(err.message, 'error');
      } finally {
        sending = false; update();
      }
    };
    await loadComments(id, token);
  }

  async function loadComments(postId, token) {
    try {
      const list = await API.comments(postId);
      if (!App.isCurrent(token)) return;
      $('#comments').innerHTML = list.length
        ? list.map((c) => `
          <div class="comment" data-comment="${c.id}">
            ${C.UserAvatar(c.author)}
            <div class="post-main">
              <div class="post-head">${C.UserLink(c.author)}<span>·</span><span title="${U.formatDetail(c.createdAt)}">${U.formatShort(c.createdAt)}</span>
                ${c.isMine ? `<button class="btn btn-outline btn-sm del" data-action="delete-comment" data-comment-id="${c.id}" data-post-id="${postId}">削除</button>` : ''}
              </div>
              <div class="post-body">${U.formatBody(c.content)}</div>
            </div>
          </div>`).join('')
        : '<div class="empty">まだコメントはありません。最初のコメントをしてみましょう</div>';
      document.querySelectorAll(`[data-comment-count-for="${postId}"]`).forEach((el) => { el.textContent = U.formatCount(list.length); });
    } catch (err) {
      if (App.isCurrent(token)) App.toast(err.message, 'error');
    }
  }

  // ---------- S09 いいねしたユーザ一覧 ----------

  async function likers(id, token) {
    App.setLayout('', `${C.PageHeader('いいねしたユーザ', { back: true })}<div id="users">${C.Skeleton(3)}</div>`);
    try {
      const users = await API.likers(id);
      if (!App.isCurrent(token)) return;
      $('#users').innerHTML = users.length
        ? users.map(C.UserListItem).join('')
        : '<div class="empty"><h3>まだいいねはありません</h3>この投稿にいいねした人がここに表示されます</div>';
    } catch (err) {
      if (App.isCurrent(token)) handleError(err);
    }
  }

  // ---------- S05 プロフィール ----------

  async function profile(username, token) {
    const me = API.me();
    const isMeRoute = me && me.username.toLowerCase() === username.toLowerCase();
    App.setLayout(isMeRoute ? 'profile' : '', `${C.PageHeader('プロフィール', { back: true })}<div id="profile">${C.Skeleton(2)}</div>`);
    let u;
    try {
      u = await API.getUser(username);
    } catch (err) {
      if (App.isCurrent(token)) handleError(err);
      return;
    }
    if (!App.isCurrent(token)) return;

    $('.page-header').outerHTML = C.PageHeader(u.displayName, { back: true, sub: `${u.postCount} 件の投稿` });
    const action = u.isMe
      ? `<a class="btn btn-outline" href="#/settings/profile">プロフィールを編集</a>`
      : C.FollowButton(u);
    $('#profile').innerHTML = `
      <div class="profile-banner"></div>
      <div class="profile-top">
        <div class="row">${C.UserAvatar(u, 96, false)}${action}</div>
        <div class="profile-name">${e(u.displayName)}</div>
        <div class="profile-handle">@${e(u.username)} ${C.FollowedByBadge(u)}</div>
        ${u.bio ? `<div class="profile-bio">${e(u.bio)}</div>` : ''}
        <div class="profile-meta">📅 ${U.formatJoined(u.createdAt)}</div>
        <div class="profile-counts">
          <span><b data-post-count>${U.formatCount(u.postCount)}</b> 投稿</span>
          <a href="#/users/${e(u.username)}/following"><b>${U.formatCount(u.followingCount)}</b> フォロー中</a>
          <a href="#/users/${e(u.username)}/followers"><b data-follower-count="${e(u.username)}">${U.formatCount(u.followerCount)}</b> フォロワー</a>
        </div>
        ${u.isMe ? '<button class="btn btn-outline btn-sm" style="margin-top:12px" data-action="logout">ログアウト</button>' : ''}
      </div>
      <nav class="tabs"><span class="tab active">投稿</span></nav>
      <div id="user-posts"></div>`;

    mountInfinite($('#user-posts'), {
      token,
      fetchPage: (cursor) => API.userPosts(u.username, cursor),
      renderItem: (p) => C.PostCard(p),
      empty: '<div class="empty">まだ投稿がありません</div>',
    });
  }

  // ---------- S06 プロフィール編集 ----------

  async function profileEdit(token) {
    const me = API.me();
    const back = `#/users/${me.username}`;
    let avatarUrl = me.avatarUrl;
    App.setLayout('profile', `
      <form id="profile-form" novalidate>
        <div class="page-header">
          <a class="icon-btn back" href="${e(back)}" aria-label="キャンセル">×</a>
          <h2 style="flex:1">プロフィールを編集</h2>
          <button class="btn" type="submit">保存</button>
        </div>
        <div class="edit-form">
          <div class="avatar-edit">
            <span id="avatar-preview">${C.UserAvatar({ ...me, avatarUrl }, 96, false)}</span>
            <input type="file" id="avatar-file" accept="image/jpeg,image/png,image/webp" hidden>
            <button type="button" class="btn btn-outline btn-sm" id="avatar-change">画像を変更</button>
            <button type="button" class="btn btn-outline btn-sm" id="avatar-remove">削除</button>
            <div class="field-error" id="avatar-error" style="width:100%"></div>
          </div>
          <div class="field" data-field="displayName">
            <label for="displayName">表示名</label>
            <input class="input" id="displayName" value="${e(me.displayName)}">
            <div class="field-error"></div>
          </div>
          <div class="field" data-field="bio">
            <label for="bio" style="display:flex;justify-content:space-between">自己紹介 <span id="bio-counter"></span></label>
            <textarea class="textarea" id="bio" rows="3">${e(me.bio)}</textarea>
            <div class="field-error"></div>
          </div>
          <div style="display:flex;gap:8px;justify-content:flex-end">
            <a class="btn btn-outline" href="${e(back)}">キャンセル</a>
            <button class="btn btn-primary" type="submit">保存</button>
          </div>
        </div>
      </form>`);

    const form = $('#profile-form');
    const bio = $('#bio');
    const updateCounter = () => { $('#bio-counter').innerHTML = counterHtml(160 - U.cpLength(bio.value), 15); };
    bio.addEventListener('input', updateCounter);
    updateCounter();

    const refreshAvatar = () => {
      $('#avatar-preview').innerHTML = C.UserAvatar({ ...me, displayName: $('#displayName').value || me.displayName, avatarUrl }, 96, false);
      $('#avatar-remove').disabled = !avatarUrl;
    };
    refreshAvatar();
    $('#avatar-change').onclick = () => $('#avatar-file').click();
    $('#avatar-remove').onclick = () => { avatarUrl = null; refreshAvatar(); };
    $('#avatar-file').onchange = async (ev) => {
      const f = ev.target.files[0];
      ev.target.value = '';
      $('#avatar-error').textContent = '';
      if (!f) return;
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(f.type) || f.size > 2 * 1024 * 1024) {
        $('#avatar-error').textContent = 'JPEG・PNG・WebP の2MB以下の画像を選んでください';
        return;
      }
      avatarUrl = await U.readFileAsDataURL(f);
      refreshAvatar();
    };

    form.onsubmit = async (ev) => {
      ev.preventDefault();
      const buttons = form.querySelectorAll('[type=submit]');
      buttons.forEach((b) => { b.disabled = true; });
      try {
        await API.updateProfile({ displayName: $('#displayName').value, bio: bio.value, avatarUrl });
        App.toast('プロフィールを保存しました');
        App.navigate(back);
      } catch (err) {
        showFieldErrors(form, err.fields || {});
        if (!err.fields) App.toast(err.message, 'error');
        buttons.forEach((b) => { b.disabled = false; });
      }
    };
  }

  // ---------- S07 フォロー中一覧 / S08 フォロワー一覧 ----------

  async function followList(username, kind, token) {
    App.setLayout('', `${C.PageHeader('', { back: true })}
      <nav class="tabs">
        <a class="tab ${kind === 'following' ? 'active' : ''}" href="#/users/${e(username)}/following">フォロー中</a>
        <a class="tab ${kind === 'followers' ? 'active' : ''}" href="#/users/${e(username)}/followers">フォロワー</a>
      </nav>
      <div id="users">${C.Skeleton(3)}</div>`);
    try {
      const [u, users] = await Promise.all([API.getUser(username), API.followList(username, kind)]);
      if (!App.isCurrent(token)) return;
      $('.page-header').outerHTML = C.PageHeader(u.displayName, { back: true, sub: `@${u.username}` });
      const empty = kind === 'following'
        ? `<div class="empty"><h3>まだ誰もフォローしていません</h3>${e(u.displayName)}さんがフォローした人がここに表示されます</div>`
        : `<div class="empty"><h3>まだフォロワーはいません</h3>${e(u.displayName)}さんをフォローした人がここに表示されます</div>`;
      $('#users').innerHTML = users.length ? users.map(C.UserListItem).join('') : empty;
    } catch (err) {
      if (App.isCurrent(token)) handleError(err);
    }
  }

  // ---------- S11 ユーザ検索（F12） ----------

  function search(query, token) {
    const initial = query.get('q') || '';
    App.setLayout('search', `
      <div class="page-header search-header">
        <form class="search-box" id="search-form" role="search">
          <span class="ico" aria-hidden="true">🔍</span>
          <input id="search-input" type="search" placeholder="ユーザID・名前で検索" value="${e(initial)}" autocomplete="off" aria-label="ユーザ検索">
          <button type="button" class="icon-btn" id="search-clear" aria-label="入力を消す">×</button>
        </form>
      </div>
      <div class="field-error" id="search-error" style="padding:0 16px"></div>
      <div id="search-results"></div>`);

    const input = $('#search-input');
    const results = $('#search-results');
    const errorBox = $('#search-error');
    let timer = null;
    let searchToken = 0;

    function run(q) {
      const keyword = q.trim().replace(/^@/, '');
      $('#search-clear').classList.toggle('hidden', !q);
      errorBox.textContent = '';
      // URL の ?q= を更新（履歴は増やさない）
      const hash = keyword ? `#/search?q=${encodeURIComponent(q.trim())}` : '#/search';
      if (location.hash !== hash) history.replaceState(null, '', hash);

      if (!keyword) {
        results.innerHTML = '<div class="empty"><h3>ユーザを探す</h3>ユーザIDや名前で検索できます</div>';
        return;
      }
      if (U.cpLength(keyword) > 50) {
        errorBox.textContent = '検索キーワードを50文字以内で入力してください';
        results.innerHTML = '';
        return;
      }
      const my = ++searchToken;
      mountInfinite(results, {
        token,
        fetchPage: async (cursor) => {
          const page = await API.searchUsers(keyword, cursor);
          if (my !== searchToken) return { items: [], nextCursor: null }; // 古い検索の結果は捨てる
          return page;
        },
        renderItem: C.UserListItem,
        empty: `<div class="empty"><h3>見つかりませんでした</h3>"${e(keyword)}" に一致するユーザは見つかりませんでした</div>`,
      });
    }

    input.addEventListener('input', () => {
      clearTimeout(timer);
      timer = setTimeout(() => run(input.value), 300); // 打つたびに検索しない
    });
    $('#search-form').onsubmit = (ev) => { ev.preventDefault(); clearTimeout(timer); run(input.value); };
    $('#search-clear').onclick = () => { input.value = ''; run(''); input.focus(); };
    App.onLeave(() => clearTimeout(timer));
    run(initial);
    if (!initial) input.focus();
  }

  // ---------- S10 404 ----------

  function notFound(message) {
    const html = `
      <div class="not-found">
        <h2>ページが見つかりません</h2>
        <p>${e(message || 'このユーザ（投稿）は存在しないか、削除されました')}</p>
        <a class="btn btn-primary" href="#/">タイムラインへ</a>
      </div>`;
    if (API.me()) App.setLayout('', `${C.PageHeader('見つかりません', { back: true })}${html}`);
    else App.setPage(`<div class="auth-wrap"><div class="auth-card">${html}</div></div>`);
  }

  function handleError(err) {
    if (err.status === 404) return notFound(err.message);
    if (err.status === 401) return App.navigate('#/login');
    App.toast(err.message, 'error');
    const main = $('.main');
    if (main) main.insertAdjacentHTML('beforeend', `<div class="empty">読み込みに失敗しました<br><br><button class="btn btn-outline" onclick="App.rerender()">再読み込み</button></div>`);
  }

  window.Views = { login, signup, timeline, postDetail, likers, profile, profileEdit, followList, search, notFound };
})();
