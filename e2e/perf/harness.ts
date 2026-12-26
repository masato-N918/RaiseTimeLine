import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import type { Browser, BrowserContext, Page } from '@playwright/test'
import { png } from '../fixtures/images.ts'

/** 計測の条件（docs/11_e2e_test.md 6.2）。結果の JSON にも残す。 */
export const CONDITIONS = {
  cpuSlowdown: 4,
  // 下り 9Mbps・上り 1.5Mbps・遅延 60ms（一般的な 4G 回線の想定）
  network: {
    offline: false,
    latency: 60,
    downloadThroughput: (9 * 1024 * 1024) / 8,
    uploadThroughput: (1.5 * 1024 * 1024) / 8,
  },
  warmup: 1,
  runs: 5,
}

const PASSWORD = 'perf-password-1'
export const emailOf = (username: string) => `${username}@example.com`

// ページに注入する web-vitals。スクリプトの中の var は外から見えないので、window に置き直す
const webVitalsPath = createRequire(import.meta.url)
  .resolve('web-vitals')
  .replace(/web-vitals\.[^/\\]*$/, 'web-vitals.iife.js')
const webVitalsScript = `${readFileSync(webVitalsPath, 'utf8')}\n;window.webVitals = webVitals`

// 投稿画像の代わり。計測用のデータには画像の実物がない
const IMAGE = png(640, 480, [200, 210, 220]).buffer.toString('base64')

type Vitals = { LCP?: number; FCP?: number; TTFB?: number; CLS?: number; INP?: number }

declare global {
  interface Window {
    webVitals: Record<
      'onLCP' | 'onFCP' | 'onTTFB' | 'onCLS' | 'onINP',
      (
        report: (metric: { name: keyof Vitals; value: number }) => void,
        options: { reportAllChanges: boolean; durationThreshold?: number },
      ) => void
    >
    __vitals: Vitals
    __longTasks: number
    __measured: Promise<number>
  }
}

/** キャッシュのない新しいブラウザを開き、CPU と回線を遅くする。username を渡すとログイン済みにする。 */
export async function openBrowser(
  browser: Browser,
  username?: string,
): Promise<{ context: BrowserContext; page: Page }> {
  const context = await browser.newContext()
  if (username) await logIn(context, username)
  await context.addInitScript({ content: webVitalsScript })
  await context.addInitScript(() => {
    window.__vitals = {}
    window.__longTasks = 0
    for (const on of ['onLCP', 'onFCP', 'onTTFB', 'onCLS', 'onINP'] as const) {
      window.webVitals[on]((metric) => (window.__vitals[metric.name] = metric.value), {
        reportAllChanges: true,
        durationThreshold: 16,
      })
    }
    new PerformanceObserver((list) => {
      for (const entry of list.getEntries()) window.__longTasks += entry.duration
    }).observe({ type: 'longtask', buffered: true })
  })

  const page = await context.newPage()
  watchTraffic(page)
  const cdp = await context.newCDPSession(page)
  await cdp.send('Network.enable')
  await cdp.send('Network.emulateNetworkConditions', CONDITIONS.network)
  await cdp.send('Emulation.setCPUThrottlingRate', { rate: CONDITIONS.cpuSlowdown })
  // page.route はすべての通信を Playwright 経由にして遅くするので、画像の URL だけを差し替える
  cdp.on('Fetch.requestPaused', ({ requestId }) => {
    void cdp
      .send('Fetch.fulfillRequest', {
        requestId,
        responseCode: 200,
        responseHeaders: [{ name: 'Content-Type', value: 'image/png' }],
        body: IMAGE,
      })
      .catch(() => {}) // 応答の前に画面を閉じたとき
  })
  await cdp.send('Fetch.enable', { patterns: [{ urlPattern: 'http://localhost/perf-images/*' }] })
  return { context, page }
}

async function logIn(context: BrowserContext, username: string) {
  const response = await context.request.post('/api/v1/auth/login', {
    data: { email: emailOf(username), password: PASSWORD },
  })
  // 8080 番で開発用のバックエンドが動いていても、計測用のユーザがいないのでここで止まる
  if (!response.ok()) {
    throw new Error(
      `${username} でログインできません（HTTP ${response.status()}）。` +
        '計測用のバックエンド（bootRunPerf）が動いていて、perf/seed.sql を流してあるかを確認してください',
    )
  }
}

export { PASSWORD }

/** 画面にあるはずのもの。selector（と text）に合う要素が min 個以上あれば満たす。 */
export type Condition = { selector: string; text?: string; min?: number }

/**
 * action を実行し、操作のイベントが起きてから、条件をすべて満たした画面が描画されるまでの時間（ミリ秒）を測る。
 * 開始も終了もブラウザの中で記録するので、Playwright との通信や要素を探す時間は含まない。
 */
export async function measure(
  page: Page,
  event: 'click' | 'input' | 'scroll',
  conditions: Condition[],
  action: () => Promise<unknown>,
): Promise<number> {
  await page.evaluate(
    ({ event, conditions }) => {
      const met = () =>
        conditions.every(({ selector, text = '', min = 1 }) => {
          const found = [...document.querySelectorAll(selector)]
          return found.filter((el) => el.textContent.includes(text)).length >= min
        })
      if (met()) throw new Error('操作の前から条件を満たしているので、時間を測れません')
      window.__measured = new Promise((resolve, reject) => {
        const timeout = setTimeout(() => reject(new Error('30秒以内に画面が変わりません')), 30_000)
        document.addEventListener(
          event,
          (e) => {
            const observer = new MutationObserver(check)
            function check() {
              if (!met()) return
              observer.disconnect()
              clearTimeout(timeout)
              // 次の描画が終わった直後を「見えた」とみなす
              requestAnimationFrame(() => {
                const channel = new MessageChannel()
                channel.port1.onmessage = () => resolve(performance.now() - e.timeStamp)
                channel.port2.postMessage(null)
              })
            }
            observer.observe(document, {
              subtree: true,
              childList: true,
              attributes: true,
              characterData: true,
            })
          },
          { capture: true, once: true },
        )
      })
    },
    { event, conditions },
  )
  await action()
  return page.evaluate(() => window.__measured)
}

/** 通信中のリクエストの数と、最後に変化した時刻。 */
const traffic = new WeakMap<Page, { inFlight: number; changedAt: number }>()

function watchTraffic(page: Page) {
  const state = { inFlight: 0, changedAt: Date.now() }
  traffic.set(page, state)
  const change = (diff: number) => () => {
    state.inFlight += diff
    state.changedAt = Date.now()
  }
  page.on('request', change(1))
  page.on('requestfinished', change(-1))
  page.on('requestfailed', change(-1))
}

/**
 * 呼んでから、通信のない状態が 0.5 秒間続くまで待ち、前の操作の影響を次の計測に残さない。
 * waitForLoadState('networkidle') は最初の読み込みで一度満たすと、画面内の移動では待たずに戻るので使えない。
 */
export async function settle(page: Page) {
  const state = traffic.get(page)!
  const calledAt = Date.now()
  const deadline = calledAt + 30_000
  while (state.inFlight > 0 || Date.now() - Math.max(state.changedAt, calledAt) < 500) {
    if (Date.now() > deadline) throw new Error('30秒たっても通信が終わりません')
    await new Promise((resolve) => setTimeout(resolve, 50))
  }
}

export const readVitals = (page: Page) =>
  page.evaluate(() => ({ ...window.__vitals, longTasks: window.__longTasks }))

export const readResources = (page: Page) =>
  page.evaluate(() => {
    const resources = performance.getEntriesByType('resource') as PerformanceResourceTiming[]
    const assets = resources.filter((r) => /\.(js|css)$/.test(new URL(r.name).pathname))
    return {
      requests: resources.length + 1, // HTML の分
      assetsKB: assets.reduce((sum, r) => sum + r.transferSize, 0) / 1024,
    }
  })
