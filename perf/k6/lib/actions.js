import { sleep } from 'k6'
import * as api from './api.js'
import { FIRST_DORMANT_USER } from './auth.js'

const SHORT_KEYWORDS = ['花子', '佐藤', 'Ta']
const LONG_KEYWORDS = ['さくら', 'はなこ', 'tanaka', 'perf_01']

const pick = (list) => list[Math.floor(Math.random() * list.length)]
export const between = (min, max) => min + Math.random() * (max - min)

/** 直前に見たタイムラインの投稿。投稿の詳細・いいねなどの対象に使う（VU ごとに別の値になる）。 */
let seenPosts = []

function readTimeline(token, type, suffix = '') {
  const first = api.timeline(token, type, null, suffix)
  if (first === null) {
    return
  }
  seenPosts = first.items
  if (first.nextCursor) {
    sleep(between(1, 2)) // 読みながらスクロールする
    api.timeline(token, type, first.nextCursor, suffix)
  }
}

const ACTIONS = [
  { weight: 35, run: (user) => readTimeline(user.token, 'all') },
  { weight: 25, run: (user) => readTimeline(user.token, 'following') },
  {
    weight: 15,
    run: ({ token }) => {
      const { id } = pick(seenPosts)
      api.getPost(token, id)
      api.getComments(token, id)
    },
  },
  {
    weight: 8,
    run: ({ token }) => {
      const { username } = pick(seenPosts).author
      api.getProfile(token, username)
      api.getUserPosts(token, username)
    },
  },
  {
    weight: 8,
    run: ({ token }) => {
      const { id } = pick(seenPosts)
      Math.random() < 0.5 ? api.like(token, id) : api.unlike(token, id)
    },
  },
  {
    weight: 5,
    run: ({ token }) =>
      api.searchUsers(token, pick(Math.random() < 0.5 ? SHORT_KEYWORDS : LONG_KEYWORDS)),
  },
  {
    weight: 4,
    run: (user) => {
      if (user.number < FIRST_DORMANT_USER && Math.random() < 0.5) {
        api.createPost(user.token, '性能テストからの投稿です')
      } else {
        api.createComment(user.token, pick(seenPosts).id, '性能テストからのコメントです')
      }
    },
  },
]
const TOTAL_WEIGHT = ACTIONS.reduce((sum, a) => sum + a.weight, 0)

/** docs/10_performance_test.md 4章の割合で、操作を1つ選んで行う。 */
export function randomAction(user) {
  if (seenPosts.length === 0) {
    readTimeline(user.token, 'all') // 最初は必ずタイムラインを開く
    return
  }
  let r = Math.random() * TOTAL_WEIGHT
  for (const action of ACTIONS) {
    r -= action.weight
    if (r < 0) {
      action.run(user)
      return
    }
  }
}

/** 動作確認用に、すべての操作を1回ずつ行う。 */
export function everyAction(user) {
  readTimeline(user.token, 'all')
  const { id, author } = pick(seenPosts)
  api.newCount(user.token, id)
  api.getPost(user.token, id)
  api.getComments(user.token, id)
  api.getProfile(user.token, author.username)
  api.getUserPosts(user.token, author.username)
  api.like(user.token, id)
  api.unlike(user.token, id)
  api.searchUsers(user.token, pick(SHORT_KEYWORDS))
  api.searchUsers(user.token, pick(LONG_KEYWORDS))
  api.createComment(user.token, id, '性能テストからのコメントです')
  api.createPost(user.token, '性能テストからの投稿です')
  readTimeline(user.token, 'following')
}

const POLL_INTERVAL_MS = 30_000
let lastPolledAt = Date.now()

/** 画面と同じく、新着件数を約30秒ごとに問い合わせる（NewPostsBanner）。 */
export function pollNewCount(user) {
  if (seenPosts.length > 0 && Date.now() - lastPolledAt >= POLL_INTERVAL_MS) {
    api.newCount(user.token, seenPosts[0].id)
    lastPolledAt = Date.now()
  }
}

/** 最悪ケースのユーザの「フォロー中」タイムライン。ほかと混ざらないよう別の名前で集計する。 */
export const readWorstCaseTimeline = (token) => readTimeline(token, 'following', '_worst')
