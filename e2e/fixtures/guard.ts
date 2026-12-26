import { expect, type BrowserContext } from '@playwright/test'

/**
 * 画面の異常（JS の例外・console.error・5xx）を集め、テストの最後に 1 件でもあれば失敗にする（X06）。
 * わざとエラーを起こすテストは、想定しているものだけを allow で許す。
 */
export class PageGuard {
  private readonly problems: string[] = []
  private readonly allowed: RegExp[] = []

  allow(pattern: RegExp) {
    this.allowed.push(pattern)
  }

  watch(context: BrowserContext) {
    context.on('weberror', (e) => this.problems.push(`JS の例外: ${e.error().message}`))
    context.on('console', (message) => {
      // 4xx でもブラウザが必ず出す行。5xx は下の response で見るので、ここでは数えない
      if (message.type() === 'error' && !message.text().startsWith('Failed to load resource')) {
        this.problems.push(`console.error: ${message.text()}`)
      }
    })
    context.on('response', (response) => {
      if (response.status() >= 500) {
        this.problems.push(`HTTP ${response.status()}: ${response.url()}`)
      }
    })
  }

  verify() {
    const unexpected = this.problems.filter((p) => !this.allowed.some((a) => a.test(p)))
    expect(unexpected, '画面で想定外のエラーが起きています').toEqual([])
  }
}
