import { expect, test as base, type Browser } from '@playwright/test'
import { uid } from '../fixtures/api.ts'
import { median, METRICS, type PageName } from './budgets.ts'
import {
  CONDITIONS,
  emailOf,
  measure,
  openBrowser,
  PASSWORD,
  readResources,
  readVitals,
  settle,
} from './harness.ts'

/** ふつうのユーザ（30 人をフォロー）と、最悪ケースのユーザ（投稿させない。docs/10_performance_test.md 3章）。 */
const USER = 'perf_050'
const WORST_CASE_USER = 'perf_100'
/** 画像 1 枚・コメント 75 件の投稿。perf/seed.sql は乱数の種を固定しているので、いつも同じ内容になる。 */
const POST_ID = 99980

type Recorder = (id: string, value: number | undefined) => void

/**
 * run をウォームアップ＋規定の回数だけ繰り返し、項目ごとの中央値を基準と比べる。
 * 値は添付（samples）で reporter に渡し、表と JSON にまとめる。
 */
async function repeat(run: (record: Recorder) => Promise<void>) {
  const samples: Record<string, number[]> = {}
  for (let i = 0; i < CONDITIONS.warmup + CONDITIONS.runs; i++) {
    await run((id, value) => {
      if (!METRICS[id]) throw new Error(`budgets.ts にない項目です: ${id}`)
      if (value === undefined) throw new Error(`${id} を計測できませんでした`)
      if (i >= CONDITIONS.warmup) (samples[id] ??= []).push(value)
    })
  }
  await base.info().attach('samples', {
    body: JSON.stringify(samples),
    contentType: 'application/json',
  })
  for (const [id, values] of Object.entries(samples)) {
    const { label, budget } = METRICS[id]
    if (budget !== undefined) {
      expect.soft(median(values), `${id} ${label}`).toBeLessThanOrEqual(budget)
    }
  }
}

/** 新しいブラウザで URL を開き、表示の指標を記録する。 */
async function loadPage(browser: Browser, target: { user?: string; url: string; content: string }) {
  const { context, page } = await openBrowser(browser, target.user)
  await page.goto(target.url)
  await page.locator(target.content).first().waitFor()
  await settle(page)
  const result = { ...(await readVitals(page)), ...(await readResources(page)) }
  await context.close()
  return result
}

base.describe('画面の初回表示（P01・P02・P11）', () => {
  const pages: Record<PageName, { user?: string; url: string; content: string }> = {
    login: { url: '/login', content: 'form' },
    timeline: { user: USER, url: '/', content: 'article' },
    post: { user: USER, url: `/posts/${POST_ID}`, content: 'ul[aria-label="コメント"] li' },
    profile: { user: USER, url: '/users/perf_001', content: 'article' },
  }
  for (const [name, target] of Object.entries(pages)) {
    base(name, async ({ browser }) => {
      await repeat(async (record) => {
        const result = await loadPage(browser, target)
        record(`P01.lcp.${name}`, result.LCP)
        record(`P01.fcp.${name}`, result.FCP)
        record(`P01.ttfb.${name}`, result.TTFB)
        record(`P02.cls.${name}`, result.CLS)
        record(`P11.requests.${name}`, result.requests)
        record(`P11.longtask.${name}`, result.longTasks)
        if (name === 'timeline') record('P11.assets', result.assetsKB)
      })
    })
  }

  base('最悪ケースのユーザの「フォロー中」（P10）', async ({ browser }) => {
    await repeat(async (record) => {
      const target = { user: WORST_CASE_USER, url: '/?tab=following', content: 'article' }
      record('P10.worst', (await loadPage(browser, target)).LCP)
    })
  })
})

base('一連の操作の反応（P02〜P09）', async ({ browser }) => {
  await repeat(async (record) => {
    const { context, page } = await openBrowser(browser)
    const tab = (href: string) =>
      page.locator(`nav[aria-label="タイムラインの種類"] a[href="${href}"]`)

    await page.goto('/login')
    await page.getByLabel('メールアドレス').fill(emailOf(USER))
    await page.getByRole('textbox', { name: 'パスワード' }).fill(PASSWORD)
    record(
      'P04.login',
      await measure(page, 'click', [{ selector: 'article' }], () =>
        page.getByRole('button', { name: 'ログイン', exact: true }).click(),
      ),
    )
    await settle(page)

    record(
      'P05.tab',
      await measure(
        page,
        'click',
        [{ selector: 'a[aria-current="page"][href="/?tab=following"]' }, { selector: 'article' }],
        () => tab('/?tab=following').click(),
      ),
    )
    await settle(page)

    const content = `性能テスト ${uid()}`
    // INP に文字入力も含めるため、1 文字ずつ入力する
    await page.getByPlaceholder('いまどうしてる？').pressSequentially(content)
    record(
      'P08.create',
      await measure(page, 'click', [{ selector: 'article:first-of-type', text: content }], () =>
        page.getByRole('button', { name: '投稿', exact: true }).click(),
      ),
    )
    await settle(page)
    record(
      'P09.like',
      await measure(
        page,
        'click',
        [{ selector: 'article:first-of-type button[aria-pressed="true"]' }],
        () => page.getByRole('article').first().getByRole('button', { name: 'いいねする' }).click(),
      ),
    )
    await settle(page)

    await tab('/').click()
    await settle(page)
    for (let n = 2; n <= 5; n++) {
      const shown = await page.locator('article').count()
      record(
        'P06.scroll',
        await measure(page, 'scroll', [{ selector: 'article', min: shown + 20 }], () =>
          page.evaluate(() => window.scrollTo(0, document.documentElement.scrollHeight)),
        ),
      )
      await settle(page)
    }

    const last = page.locator('article').last()
    record(
      'P05.post',
      await measure(
        page,
        'click',
        [{ selector: 'h1', text: '投稿' }, { selector: 'article' }],
        () => last.locator('a[href^="/posts/"]').first().click(),
      ),
    )
    await settle(page)
    record(
      'P05.profile',
      await measure(
        page,
        'click',
        [{ selector: 'section[aria-label="プロフィール"]' }, { selector: 'article' }],
        () => page.locator('article a[href^="/users/"]').first().click(),
      ),
    )
    await settle(page)

    await page.getByRole('link', { name: '検索' }).click()
    record(
      'P07.search',
      await measure(page, 'input', [{ selector: 'ul[aria-label="検索結果"] li' }], () =>
        page.getByRole('searchbox').fill('佐藤花子'),
      ),
    )
    await settle(page)

    const vitals = await readVitals(page)
    record('P02.cls.session', vitals.CLS)
    record('P03.inp.session', vitals.INP)
    await context.close()
  })
})
