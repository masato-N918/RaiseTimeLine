# 画面モック（静的 HTML / CSS / JS）

実装の前に画面と操作の流れを確かめるための、静的なモックです。
バックエンドは使わず、ダミーデータをブラウザの localStorage に保存して動きます。

## 開き方

`mock/index.html` をブラウザで開くだけです（サーバ不要）。

## ログイン用アカウント

パスワードはすべて `password123` です。

| メールアドレス | ユーザ | 自分（たろう）との関係 |
|---|---|---|
| `taro@example.com` | たろう `@taro_dev` | ― |
| `hanako@example.com` | はなこ `@hanako` | 相互フォロー |
| `jiro@example.com` | じろう `@jiro` | 相互フォロー |
| `saburo@example.com` | さぶろう `@saburo` | 相手だけがフォロー中（「フォローバック」が出る） |
| `shiro@example.com` | しろう `@shiro` | 関係なし |
| `yuki@example.com` | ゆき `@yuki_ux` | 関係なし |
| `jiro.dev@example.com` | じろう（開発用） `@jiro_dev` | 関係なし（検索の並び順の確認用） |
| `hanamaru@example.com` | はなまる `@hanamaru_x` | 関係なし（検索の確認用） |

新規登録（S02）で作ったアカウントでもログインできます。

## 盛り込んでいるもの

| 画面 | URL（ハッシュ） | 機能 |
|---|---|---|
| S01 ログイン | `#/login` | F02 |
| S02 新規登録 | `#/signup` | F01 |
| S03 タイムライン | `#/`、`#/?tab=following` | F03, F04, F05, F06, F07, F11 |
| S04 投稿詳細 | `#/posts/{postId}` | F03, F04, F05, F07, F08, F11 |
| S05 プロフィール | `#/users/{username}` | F05, F07, F09, F10, F11 |
| S06 プロフィール編集 | `#/settings/profile` | F09 |
| S07 / S08 フォロー中・フォロワー一覧 | `#/users/{username}/following`、`/followers` | F10, F11 |
| S09 いいねしたユーザ一覧 | `#/posts/{postId}/likes` | F07, F10, F11 |
| S10 404 | 上記以外・存在しないユーザ／投稿 | F11 |
| S11 ユーザ検索 | `#/search?q={キーワード}` | F10, F11, F12 |

モーダル：投稿編集、削除確認、画像の拡大表示。

## モック用の操作（サイドメニュー下部）

- **通信エラーを試す**：オンにすると API 呼び出しが失敗します。いいね・フォローの楽観的更新が元に戻る動き（NFR-41）を確認できます。
- **モックのデータをリセット**：初期データに戻してログアウトします。

## ファイル構成

| ファイル | 役割 |
|---|---|
| `index.html` | 入口。スクリプトを順に読み込む（`file://` で動くよう ES Modules は使わない） |
| `css/style.css` | 見た目（PC はサイドメニュー、幅 700px 以下は下部タブバー） |
| `js/util.js` | 日時・件数の表示、HTML エスケープ、文字数（コードポイント単位） |
| `js/data.js` | ダミーデータと、API の代わりの関数（項目名は `docs/05_api.md` に合わせている） |
| `js/components.js` | `PostCard` / `LikeButton` / `FollowButton` / `UserListItem` などの共通部品 |
| `js/views.js` | 画面 S01〜S11 |
| `js/app.js` | ルーター、レイアウト、トースト、モーダル、クリック処理 |

## 注意

- 本番の仕様を確かめるためのモックで、認証やセキュリティは本物ではありません（パスワードも平文で localStorage に保存しています）。
- 添付した画像も localStorage に保存するため、大きい画像を何枚も投稿すると保存しきれず、再読み込みで消えることがあります。
