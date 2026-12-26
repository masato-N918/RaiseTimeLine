import http from 'k6/http'
import { check } from 'k6'

export const BASE_URL = `${__ENV.TARGET || 'http://host.docker.internal:8080'}/api/v1`

/**
 * API の呼び出し。name タグで集計する（付けないと /posts/1 と /posts/2 が別々に数えられる）。
 * 成功（2xx）を check で確かめ、レスポンスの JSON を返す。失敗したら null を返す。
 */
function request(token, name, method, path, body = null, contentType = 'application/json') {
  const headers = { Authorization: `Bearer ${token}` }
  if (body !== null) {
    headers['Content-Type'] = contentType
  }
  const res = http.request(method, `${BASE_URL}${path}`, body, { headers, tags: { name } })
  const ok = check(res, { '成功（2xx）': (r) => r.status >= 200 && r.status < 300 }, { name })
  return ok ? res.json() : null
}

/** タイムライン。name は timeline_all / timeline_all_next のように、先頭と続きを分ける。 */
export function timeline(token, type, cursor = null, suffix = '') {
  const name = `timeline_${type}${suffix}${cursor ? '_next' : ''}`
  const page = request(
    token,
    name,
    'GET',
    `/timeline?type=${type}${cursor ? `&cursor=${cursor}` : ''}`,
  )
  // 速くても中身が空では意味がないので、投稿が入っていることも確かめる
  check(page, { 'タイムラインに投稿がある': (p) => p !== null && p.items.length > 0 }, { name })
  return page
}

export function newCount(token, since) {
  return request(token, 'timeline_new_count', 'GET', `/timeline/new-count?type=all&since=${since}`)
}

export function searchUsers(token, keyword) {
  // 3文字未満は trigram のインデックスが効かないので分けて集計する（F12）
  const name = [...keyword].length < 3 ? 'users_search_short' : 'users_search'
  const page = request(token, name, 'GET', `/users?q=${encodeURIComponent(keyword)}`)
  check(page, { '検索結果がある': (p) => p !== null && p.items.length > 0 }, { name })
  return page
}

export const getPost = (token, id) => request(token, 'post_detail', 'GET', `/posts/${id}`)

export const getComments = (token, id) =>
  request(token, 'comments_list', 'GET', `/posts/${id}/comments`)

export const getProfile = (token, username) =>
  request(token, 'profile', 'GET', `/users/${username}`)

export const getUserPosts = (token, username) =>
  request(token, 'user_posts', 'GET', `/users/${username}/posts`)

export const like = (token, id) => request(token, 'like', 'PUT', `/posts/${id}/likes/me`)

export const unlike = (token, id) => request(token, 'unlike', 'DELETE', `/posts/${id}/likes/me`)

export const createComment = (token, id, content) =>
  request(token, 'comment_create', 'POST', `/posts/${id}/comments`, JSON.stringify({ content }))

/** 投稿は multipart/form-data。k6 はファイルがないと multipart にしないので、本文を自分で組み立てる。 */
export function createPost(token, content) {
  const boundary = 'raisetimeline-perf-boundary'
  const body =
    `--${boundary}\r\nContent-Disposition: form-data; name="content"\r\n\r\n` +
    `${content}\r\n--${boundary}--\r\n`
  return request(
    token,
    'post_create',
    'POST',
    '/posts',
    body,
    `multipart/form-data; boundary=${boundary}`,
  )
}
