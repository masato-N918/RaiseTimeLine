/*
 * ダミーデータと「API の代わり」の関数。
 * 本番では Spring Boot の REST API（docs/05_api.md）を呼ぶ部分を、ここで localStorage 上の
 * データに対して行う。レスポンスの項目名（likeCount / commentCount / likedByMe / isFollowing など）は
 * docs/02_features/00_feature_list.md の「件数・状態フィールドの一貫性」に揃えている。
 */
(function () {
  'use strict';

  const STORAGE_KEY = 'rtl-mock-db-v2';
  const SESSION_KEY = 'rtl-mock-session-v1';
  const PAGE_SIZE = 20; // NFR-10

  // ---------- 初期データ ----------

  /** 毎回同じ乱数列になる簡易乱数（データを再現できるように） */
  function seededRandom(seed) {
    let s = seed;
    return () => {
      s = (s * 1664525 + 1013904223) % 4294967296;
      return s / 4294967296;
    };
  }

  function createSeed() {
    const now = Date.now();
    const min = 60 * 1000;
    const hour = 60 * min;
    const day = 24 * hour;
    const ago = (ms) => new Date(now - ms).toISOString();
    const rand = seededRandom(42);

    const users = [
      { id: 1, username: 'taro_dev', displayName: 'たろう', email: 'taro@example.com', bio: 'RaiseTimeLine を作っています。Spring Boot と React の勉強中。', createdAt: ago(40 * day) },
      { id: 2, username: 'hanako', displayName: 'はなこ', email: 'hanako@example.com', bio: 'Java と React を勉強中です', createdAt: ago(35 * day) },
      { id: 3, username: 'jiro', displayName: 'じろう', email: 'jiro@example.com', bio: 'Spring Boot 好き。JPA の N+1 と日々戦っています。', createdAt: ago(30 * day) },
      { id: 4, username: 'saburo', displayName: 'さぶろう', email: 'saburo@example.com', bio: 'React 勉強中…TypeScript の型パズルが楽しい', createdAt: ago(20 * day) },
      { id: 5, username: 'shiro', displayName: 'しろう', email: 'shiro@example.com', bio: 'インフラ担当。AWS と Docker が好き。', createdAt: ago(15 * day) },
      { id: 6, username: 'yuki_ux', displayName: 'ゆき', email: 'yuki@example.com', bio: '', createdAt: ago(3 * day) },
      { id: 7, username: 'jiro_dev', displayName: 'じろう（開発用）', email: 'jiro.dev@example.com', bio: 'じろうの開発用アカウントです', createdAt: ago(2 * day) },
      { id: 8, username: 'hanamaru_x', displayName: 'はなまる', email: 'hanamaru@example.com', bio: 'よろしくお願いします', createdAt: ago(1 * day) },
    ].map((u) => ({ ...u, password: 'password123', avatarUrl: null }));

    // follows: follower → followee
    const followPairs = [
      [1, 2], [1, 3],            // たろう → はなこ, じろう
      [2, 1], [2, 3], [2, 5],    // はなこ → たろう（相互）, じろう, しろう
      [3, 2], [3, 1],            // じろう → はなこ, たろう
      [4, 1], [4, 2],            // さぶろう → たろう（フォローバック待ち）, はなこ
      [5, 2], [5, 3],
      [6, 2],
    ];
    const follows = followPairs.map(([a, b], i) => ({
      followerId: a, followeeId: b, createdAt: ago((followPairs.length - i) * 7 * hour),
    }));

    const texts = [
      [2, '今日は JPA の N+1 問題を勉強した'],
      [3, 'fetch join べんり'],
      [4, 'useInfiniteQuery でタイムラインの無限スクロールができた🎉'],
      [5, 'docker compose up 一発で PostgreSQL と S3 互換ストレージが立ち上がるの最高'],
      [1, 'RaiseTimeLine の要件定義書が書き終わった！\n次は画面モックを作ります。'],
      [2, 'Flyway のマイグレーションファイル名、V1__init.sql みたいにアンダースコア2つなの忘れがち'],
      [3, 'Spring Security の設定、毎回調べてる気がする'],
      [4, 'React 19 の use() フック試してみた'],
      [6, 'はじめまして！よろしくお願いします'],
      [5, 'ALB のヘルスチェックは /actuator/health にした'],
      [2, '参考になった記事 https://spring.io/guides'],
      [1, 'いいね数とコメント数を1回のクエリでまとめて取る方法を考え中'],
      [3, 'BCrypt の上限が72バイトなの知らなかった'],
      [4, 'CSS の aspect-ratio べんり'],
      [2, 'カーソル方式のページング、OFFSET より速いのはわかるけど実装が少し難しい'],
      [5, 'S3 のバケットは公開しない。CloudFront 経由で配信する。'],
      [1, 'HTML がそのまま表示されるかのテスト <script>alert("xss")</script> ← エスケープされていればOK'],
      [3, '論理削除にすると件数の集計で deleted_at IS NULL を忘れがち'],
      [2, 'ランチはカレー🍛'],
      [4, 'ESLint と Prettier を入れた'],
      [6, 'デザインの勉強をしています。UI の余白って大事ですね'],
      [5, 'Testcontainers で PostgreSQL 18 を立ち上げてテストしている'],
      [3, '複合主キーのエンティティ、@IdClass と @EmbeddedId どっち派？'],
      [2, '今日は早めに寝ます。おやすみなさい'],
      [1, '楽観的更新：押した瞬間に♥が付いて、失敗したら戻す'],
      [4, 'TanStack Query のキャッシュの invalidate のタイミングで悩む'],
      [5, 'セキュリティグループは最小限に絞る'],
      [2, '週末は勉強会に参加してきます！'],
      [3, 'MockMvc でのテスト、慣れると速い'],
      [4, 'Vite の起動が速すぎて感動'],
      [1, '280文字制限は、絵文字も1文字として数えます👍'],
      [2, 'コメントは1階層だけ、という仕様にした'],
      [5, 'RDS の自動バックアップは保持7日'],
      [3, 'JWT の有効期限どうするか問題'],
      [6, '朝の散歩が気持ちいい季節'],
      [2, 'Java 25 の新機能を調べている'],
      [4, 'コンポーネント分割、PostCard と UserListItem を共通化した'],
      [3, '@Transactional(readOnly = true) を付け忘れていた'],
      [1, 'Issue を立ててからブランチを切る運用にしました'],
      [5, 'CloudWatch Logs でログを見られるようにした'],
      [2, 'はじめての投稿です！'],
    ];

    // 古い順に作るので、texts の末尾ほど古い投稿にする
    const posts = [];
    const n = texts.length;
    texts.slice().reverse().forEach(([userId, content], i) => {
      const id = i + 1;
      const age = (n - i) * 5 * hour + Math.floor(rand() * 3 * hour) - 4 * hour;
      const created = Math.max(age, (n - i) * 2 * min);
      const imgCount = [0, 0, 0, 1, 0, 2, 0, 0, 3, 0, 4, 0][id % 12];
      posts.push({
        id,
        userId,
        content,
        images: Array.from({ length: imgCount }, (_, k) => U.placeholderImage(`${id}-${k}`, `photo ${k + 1}`)),
        createdAt: ago(created),
        editedAt: id % 9 === 0 ? ago(created - 10 * min) : null,
        deletedAt: null,
      });
    });
    // 一番新しい投稿は「3分前」になるよう調整
    posts[posts.length - 1].createdAt = ago(3 * min);

    const likes = [];
    posts.forEach((p) => {
      users.forEach((u) => {
        if (u.id !== p.userId && rand() < 0.35) likes.push({ userId: u.id, postId: p.id, createdAt: p.createdAt });
      });
    });

    const commentTexts = [
      'わかります！', 'fetch join を使うと解決できますよ', 'いいですね👍', '参考になります',
      'それ私もハマりました', 'ありがとうございます！試してみます', 'おつかれさまです', 'なるほど〜',
    ];
    const comments = [];
    let cid = 1;
    posts.forEach((p) => {
      const count = Math.floor(rand() * 4);
      for (let k = 0; k < count; k++) {
        const author = users[Math.floor(rand() * users.length)];
        comments.push({
          id: cid++,
          postId: p.id,
          userId: author.id,
          content: commentTexts[Math.floor(rand() * commentTexts.length)],
          createdAt: new Date(new Date(p.createdAt).getTime() + (k + 1) * 7 * min).toISOString(),
          deletedAt: null,
        });
      }
    });

    return { users, posts, likes, comments, follows, seq: { user: users.length, post: posts.length, comment: cid - 1 } };
  }

  // ---------- 保存と読み込み ----------

  let db = load();

  function load() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) return JSON.parse(raw);
    } catch (e) { /* 壊れていたら作り直す */ }
    const seed = createSeed();
    save(seed);
    return seed;
  }

  function save(data = db) {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(data));
    } catch (e) {
      // 画像を大量に入れて容量を超えた場合など
      console.warn('localStorage に保存できませんでした', e);
    }
  }

  function reset() {
    db = createSeed();
    save();
  }

  // ---------- セッション（JWT の代わり） ----------

  const session = {
    get userId() {
      const v = localStorage.getItem(SESSION_KEY);
      return v ? Number(v) : null;
    },
    set(userId) { localStorage.setItem(SESSION_KEY, String(userId)); },
    clear() { localStorage.removeItem(SESSION_KEY); },
  };

  // ---------- エラー ----------

  class ApiError extends Error {
    constructor(status, code, message, fields) {
      super(message);
      this.status = status;
      this.code = code;
      this.fields = fields || {};
    }
  }

  /** 通信エラーを試すスイッチ（NFR-41 の「失敗したら元に戻す」を確認するため） */
  const settings = { simulateError: false };

  /** API 呼び出しっぽい待ち時間 */
  async function latency(ms = 250) {
    await U.sleep(ms);
    if (settings.simulateError) throw new ApiError(500, 'NETWORK_ERROR', '通信に失敗しました。時間をおいて再度お試しください');
  }

  function requireLogin() {
    const id = session.userId;
    const me = db.users.find((u) => u.id === id);
    if (!me) throw new ApiError(401, 'UNAUTHORIZED', 'ログインしてください');
    return me;
  }

  // ---------- 変換（エンティティ → レスポンス） ----------

  const findUser = (id) => db.users.find((u) => u.id === id);
  const findUserByName = (username) =>
    db.users.find((u) => u.username.toLowerCase() === String(username).toLowerCase());
  const livePost = (id) => db.posts.find((p) => p.id === id && !p.deletedAt);

  function userSummary(u) {
    return { id: u.id, username: u.username, displayName: u.displayName, avatarUrl: u.avatarUrl };
  }

  function userRelation(u, meId) {
    return {
      ...userSummary(u),
      bio: u.bio,
      isMe: u.id === meId,
      isFollowing: db.follows.some((f) => f.followerId === meId && f.followeeId === u.id),
      isFollowedBy: db.follows.some((f) => f.followerId === u.id && f.followeeId === meId),
    };
  }

  function postView(p, meId) {
    return {
      id: p.id,
      author: userSummary(findUser(p.userId)),
      content: p.content,
      images: p.images,
      createdAt: p.createdAt,
      editedAt: p.editedAt,
      likeCount: db.likes.filter((l) => l.postId === p.id).length,
      commentCount: db.comments.filter((c) => c.postId === p.id && !c.deletedAt).length,
      likedByMe: db.likes.some((l) => l.postId === p.id && l.userId === meId),
    };
  }

  /** カーソル方式のページング（id の降順、cursor より小さい id から PAGE_SIZE 件） */
  function paginate(list, cursor, map) {
    const sorted = list.slice().sort((a, b) => b.id - a.id);
    const start = cursor ? sorted.filter((x) => x.id < cursor) : sorted;
    const page = start.slice(0, PAGE_SIZE);
    const nextCursor = start.length > PAGE_SIZE ? page[page.length - 1].id : null;
    return { items: page.map(map), nextCursor };
  }

  // ---------- 入力チェック ----------

  const USERNAME_RE = /^[A-Za-z0-9_]{3,15}$/;
  const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

  function validateRegister(input) {
    const fields = {};
    const username = (input.username || '').trim();
    const displayName = (input.displayName || '').trim();
    const email = (input.email || '').trim();
    const password = input.password || '';
    if (!USERNAME_RE.test(username)) fields.username = 'ユーザIDは3〜15文字の半角英数字と_で入力してください';
    else if (findUserByName(username)) fields.username = 'このユーザIDはすでに使われています';
    const dl = U.cpLength(displayName);
    if (dl < 1 || dl > 50) fields.displayName = '表示名は1〜50文字で入力してください';
    if (!EMAIL_RE.test(email) || email.length > 255) fields.email = 'メールアドレスの形式が正しくありません';
    else if (db.users.some((u) => u.email.toLowerCase() === email.toLowerCase())) fields.email = 'このメールアドレスはすでに登録されています';
    if (password.length < 8 || password.length > 72 || !/[A-Za-z]/.test(password) || !/[0-9]/.test(password)) {
      fields.password = 'パスワードは8文字以上で、英字と数字を含めてください';
    }
    return { fields, username, displayName, email, password };
  }

  // ---------- API ----------

  const API = {
    PAGE_SIZE,
    settings,
    session,
    reset,
    ApiError,
    validateRegister,

    /** GET /auth/me */
    me() {
      const id = session.userId;
      const u = id && findUser(id);
      return u ? { ...userSummary(u), bio: u.bio } : null;
    },

    /** POST /auth/register（F01） */
    async register(input) {
      await U.sleep(400);
      const v = validateRegister(input);
      if (Object.keys(v.fields).length) throw new ApiError(400, 'VALIDATION_ERROR', '入力内容を確認してください', v.fields);
      const user = {
        id: ++db.seq.user,
        username: v.username,
        displayName: v.displayName,
        email: v.email,
        password: v.password,
        bio: '',
        avatarUrl: null,
        createdAt: new Date().toISOString(),
      };
      db.users.push(user);
      save();
      session.set(user.id);
      return userSummary(user);
    },

    /** POST /auth/login（F02） */
    async login(email, password) {
      await U.sleep(400);
      const u = db.users.find((x) => x.email.toLowerCase() === String(email).trim().toLowerCase());
      if (!u || u.password !== password) throw new ApiError(401, 'INVALID_CREDENTIALS', 'メールアドレスまたはパスワードが違います');
      session.set(u.id);
      return userSummary(u);
    },

    logout() { session.clear(); },

    /** GET /timeline?type=all|following&cursor=（F06） */
    async timeline(type, cursor) {
      await latency(cursor ? 500 : 350);
      const me = requireLogin();
      let list = db.posts.filter((p) => !p.deletedAt);
      if (type === 'following') {
        const ids = new Set(db.follows.filter((f) => f.followerId === me.id).map((f) => f.followeeId));
        ids.add(me.id);
        list = list.filter((p) => ids.has(p.userId));
      }
      return paginate(list, cursor, (p) => postView(p, me.id));
    },

    followingCount() {
      const me = requireLogin();
      return db.follows.filter((f) => f.followerId === me.id).length;
    },

    /** POST /posts（F03, F04） */
    async createPost(content, images) {
      await latency(400);
      const me = requireLogin();
      const text = (content || '').trim();
      if (U.cpLength(text) > 280) throw new ApiError(400, 'VALIDATION_ERROR', '280文字以内で入力してください');
      if (!text && !images.length) throw new ApiError(400, 'VALIDATION_ERROR', '本文か画像を入力してください');
      if (images.length > 4) throw new ApiError(400, 'VALIDATION_ERROR', '画像は4枚まで添付できます');
      const post = {
        id: ++db.seq.post, userId: me.id, content: text, images: images.slice(),
        createdAt: new Date().toISOString(), editedAt: null, deletedAt: null,
      };
      db.posts.push(post);
      save();
      return postView(post, me.id);
    },

    /** GET /posts/{postId} */
    async getPost(id) {
      await latency(250);
      const me = requireLogin();
      const p = livePost(Number(id));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      return postView(p, me.id);
    },

    /** PATCH /posts/{postId}（F05） */
    async updatePost(id, content) {
      await latency(300);
      const me = requireLogin();
      const p = livePost(Number(id));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      if (p.userId !== me.id) throw new ApiError(403, 'FORBIDDEN', '自分の投稿だけ編集できます');
      const text = (content || '').trim();
      if (U.cpLength(text) > 280) throw new ApiError(400, 'VALIDATION_ERROR', '280文字以内で入力してください');
      if (!text && !p.images.length) throw new ApiError(400, 'VALIDATION_ERROR', '本文か画像を入力してください');
      p.content = text;
      p.editedAt = new Date().toISOString();
      save();
      return postView(p, me.id);
    },

    /** DELETE /posts/{postId}（F05：論理削除） */
    async deletePost(id) {
      await latency(300);
      const me = requireLogin();
      const p = livePost(Number(id));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      if (p.userId !== me.id) throw new ApiError(403, 'FORBIDDEN', '自分の投稿だけ削除できます');
      p.deletedAt = new Date().toISOString();
      save();
    },

    /** PUT /posts/{postId}/likes/me（F07：冪等） */
    async like(postId) {
      await latency(400);
      const me = requireLogin();
      const p = livePost(Number(postId));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      if (!db.likes.some((l) => l.postId === p.id && l.userId === me.id)) {
        db.likes.push({ userId: me.id, postId: p.id, createdAt: new Date().toISOString() });
        save();
      }
      return { likeCount: postView(p, me.id).likeCount, likedByMe: true };
    },

    /** DELETE /posts/{postId}/likes/me（F07：冪等） */
    async unlike(postId) {
      await latency(400);
      const me = requireLogin();
      const p = livePost(Number(postId));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      db.likes = db.likes.filter((l) => !(l.postId === p.id && l.userId === me.id));
      save();
      return { likeCount: postView(p, me.id).likeCount, likedByMe: false };
    },

    /** GET /posts/{postId}/likes（F07） */
    async likers(postId) {
      await latency(300);
      const me = requireLogin();
      const p = livePost(Number(postId));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      return db.likes
        .filter((l) => l.postId === p.id)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .map((l) => userRelation(findUser(l.userId), me.id));
    },

    /** GET /posts/{postId}/comments（F08：古い順） */
    async comments(postId) {
      await latency(300);
      const me = requireLogin();
      return db.comments
        .filter((c) => c.postId === Number(postId) && !c.deletedAt)
        .sort((a, b) => a.id - b.id)
        .map((c) => ({ id: c.id, content: c.content, createdAt: c.createdAt, author: userSummary(findUser(c.userId)), isMine: c.userId === me.id }));
    },

    /** POST /posts/{postId}/comments（F08） */
    async addComment(postId, content) {
      await latency(300);
      const me = requireLogin();
      const p = livePost(Number(postId));
      if (!p) throw new ApiError(404, 'POST_NOT_FOUND', 'この投稿は存在しないか、削除されました');
      const text = (content || '').trim();
      const len = U.cpLength(text);
      if (len < 1 || len > 280) throw new ApiError(400, 'VALIDATION_ERROR', 'コメントは1〜280文字で入力してください');
      const c = { id: ++db.seq.comment, postId: p.id, userId: me.id, content: text, createdAt: new Date().toISOString(), deletedAt: null };
      db.comments.push(c);
      save();
    },

    /** DELETE /comments/{commentId}（F08：論理削除、本人のみ） */
    async deleteComment(commentId) {
      await latency(300);
      const me = requireLogin();
      const c = db.comments.find((x) => x.id === Number(commentId) && !x.deletedAt);
      if (!c) throw new ApiError(404, 'COMMENT_NOT_FOUND', 'コメントが見つかりません');
      if (c.userId !== me.id) throw new ApiError(403, 'FORBIDDEN', '自分のコメントだけ削除できます');
      c.deletedAt = new Date().toISOString();
      save();
    },

    /**
     * GET /users?q=（F12：ユーザID・表示名の部分一致、大文字小文字を区別しない）
     * 並び順：ユーザIDの完全一致 → 前方一致 → その他、同順位はユーザIDの昇順。
     */
    async searchUsers(q, cursor) {
      await latency(cursor ? 450 : 300);
      const me = requireLogin();
      const keyword = String(q || '').trim().replace(/^@/, '').toLowerCase();
      const len = U.cpLength(keyword);
      if (len < 1 || len > 50) {
        throw new ApiError(400, 'VALIDATION_ERROR', '検索キーワードを50文字以内で入力してください', { q: '検索キーワードを50文字以内で入力してください' });
      }
      // 本番では LIKE のワイルドカード（% _ \）をエスケープする。ここでは includes なので文字として比較される
      const rank = (u) => {
        const name = u.username.toLowerCase();
        if (name === keyword) return 0;
        if (name.startsWith(keyword)) return 1;
        return 2;
      };
      const hits = db.users
        .filter((u) => u.username.toLowerCase().includes(keyword) || u.displayName.toLowerCase().includes(keyword))
        .sort((a, b) => rank(a) - rank(b) || a.username.localeCompare(b.username));
      const start = cursor ? Number(cursor) : 0;
      const page = hits.slice(start, start + PAGE_SIZE);
      const next = start + PAGE_SIZE < hits.length ? String(start + PAGE_SIZE) : null;
      return { items: page.map((u) => userRelation(u, me.id)), nextCursor: next };
    },

    /** GET /users/{username}（F09） */
    async getUser(username) {
      await latency(250);
      const me = requireLogin();
      const u = findUserByName(username);
      if (!u) throw new ApiError(404, 'USER_NOT_FOUND', 'このユーザは存在しません');
      return {
        ...userRelation(u, me.id),
        createdAt: u.createdAt,
        postCount: db.posts.filter((p) => p.userId === u.id && !p.deletedAt).length,
        followingCount: db.follows.filter((f) => f.followerId === u.id).length,
        followerCount: db.follows.filter((f) => f.followeeId === u.id).length,
      };
    },

    /** GET /users/{username}/posts（F09） */
    async userPosts(username, cursor) {
      await latency(cursor ? 500 : 300);
      const me = requireLogin();
      const u = findUserByName(username);
      if (!u) throw new ApiError(404, 'USER_NOT_FOUND', 'このユーザは存在しません');
      return paginate(db.posts.filter((p) => p.userId === u.id && !p.deletedAt), cursor, (p) => postView(p, me.id));
    },

    /** PATCH /users/me ＋ PUT/DELETE /users/me/avatar（F09） */
    async updateProfile({ displayName, bio, avatarUrl }) {
      await latency(400);
      const me = requireLogin();
      const fields = {};
      const name = (displayName || '').trim();
      const dl = U.cpLength(name);
      if (dl < 1 || dl > 50) fields.displayName = '表示名は1〜50文字で入力してください';
      if (U.cpLength(bio || '') > 160) fields.bio = '自己紹介は160文字以内で入力してください';
      if (Object.keys(fields).length) throw new ApiError(400, 'VALIDATION_ERROR', '入力内容を確認してください', fields);
      me.displayName = name;
      me.bio = (bio || '').trim();
      me.avatarUrl = avatarUrl;
      save();
    },

    /** PUT /users/{username}/follow（F10：冪等、自分は不可） */
    async follow(username) {
      await latency(350);
      const me = requireLogin();
      const u = findUserByName(username);
      if (!u) throw new ApiError(404, 'USER_NOT_FOUND', 'このユーザは存在しません');
      if (u.id === me.id) throw new ApiError(400, 'CANNOT_FOLLOW_SELF', '自分自身はフォローできません');
      if (!db.follows.some((f) => f.followerId === me.id && f.followeeId === u.id)) {
        db.follows.push({ followerId: me.id, followeeId: u.id, createdAt: new Date().toISOString() });
        save();
      }
    },

    /** DELETE /users/{username}/follow（F10：冪等） */
    async unfollow(username) {
      await latency(350);
      const me = requireLogin();
      const u = findUserByName(username);
      if (!u) throw new ApiError(404, 'USER_NOT_FOUND', 'このユーザは存在しません');
      db.follows = db.follows.filter((f) => !(f.followerId === me.id && f.followeeId === u.id));
      save();
    },

    /** GET /users/{username}/following ・ /followers（F10：フォローした日時の新しい順） */
    async followList(username, kind) {
      await latency(300);
      const me = requireLogin();
      const u = findUserByName(username);
      if (!u) throw new ApiError(404, 'USER_NOT_FOUND', 'このユーザは存在しません');
      const rows = kind === 'following'
        ? db.follows.filter((f) => f.followerId === u.id).map((f) => ({ f, uid: f.followeeId }))
        : db.follows.filter((f) => f.followeeId === u.id).map((f) => ({ f, uid: f.followerId }));
      return rows
        .sort((a, b) => b.f.createdAt.localeCompare(a.f.createdAt))
        .map((r) => userRelation(findUser(r.uid), me.id));
    },
  };

  window.API = API;
})();
