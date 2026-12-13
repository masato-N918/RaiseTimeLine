import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { linkify } from './linkify'

function renderText(text: string) {
  return render(<p data-testid="body">{linkify(text)}</p>)
}

describe('linkify', () => {
  it('http(s) の URL だけをリンクにする', () => {
    renderText('参考: https://example.com/a?b=1 と ftp://example.com')
    const link = screen.getByRole('link')
    expect(link).toHaveAttribute('href', 'https://example.com/a?b=1')
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    expect(screen.getByTestId('body')).toHaveTextContent(
      '参考: https://example.com/a?b=1 と ftp://example.com',
    )
  })

  it('URL の後ろの句読点や全角文字はリンクに含めない', () => {
    renderText('見て https://example.com。と (http://example.org).')
    const links = screen.getAllByRole('link')
    expect(links.map((a) => a.getAttribute('href'))).toEqual([
      'https://example.com',
      'http://example.org',
    ])
  })

  it('HTML は文字列として表示する', () => {
    renderText('<script>alert(1)</script><b>太字</b>')
    const body = screen.getByTestId('body')
    expect(body).toHaveTextContent('<script>alert(1)</script><b>太字</b>')
    expect(body.querySelector('script')).toBeNull()
    expect(body.querySelector('b')).toBeNull()
  })

  it('javascript: はリンクにしない', () => {
    renderText('javascript:alert(1)')
    expect(screen.queryByRole('link')).toBeNull()
  })
})
