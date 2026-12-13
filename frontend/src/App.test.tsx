import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { App } from './App'
import { AuthProvider } from './features/auth/AuthProvider'
import { authBody, fakeApi, json, unauthorized } from './test/fakeApi'

function renderApp(path: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** ログイン後のホーム画面が読み込むタイムライン（ここでは空）。 */
const emptyTimeline = {
  'GET /timeline?type=all&limit=20': () => json(200, { items: [], nextCursor: null }),
}

const bodyOf = (init: RequestInit) => JSON.parse(String(init.body))

describe('起動時のログイン状態の復元', () => {
  it('リフレッシュトークンが有効なら、ログインしたままタイムラインが見られる', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': () => json(200, authBody()),
    })

    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
  })

  it('未ログインでタイムラインを開くと、ログイン画面に移る', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
    })

    renderApp('/')

    expect(await screen.findByRole('button', { name: 'ログイン' })).toBeInTheDocument()
  })

  it('ログイン中にログイン・新規登録画面を開くと、タイムラインに移る', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': () => json(200, authBody()),
    })

    renderApp('/signup')

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
  })
})

describe('S01 ログイン', () => {
  it('正しいメールとパスワードでログインすると、タイムラインが表示される', async () => {
    const api = fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
      'POST /auth/login': () => json(200, authBody()),
    })
    const user = userEvent.setup()
    renderApp('/')

    await user.type(await screen.findByLabelText('メールアドレス'), 'taro@example.com')
    await user.type(screen.getByLabelText('パスワード'), 'passw0rd123')
    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
    const login = api.calls.find((c) => c.key === 'POST /auth/login')!
    expect(bodyOf(login.init)).toEqual({ email: 'taro@example.com', password: 'passw0rd123' })
  })

  it('メールまたはパスワードが違うと、どちらが違うか伝えずにエラーを出す', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
      'POST /auth/login': () =>
        json(401, {
          code: 'INVALID_CREDENTIALS',
          message: 'メールアドレスまたはパスワードが違います',
        }),
    })
    const user = userEvent.setup()
    renderApp('/login')

    await user.type(await screen.findByLabelText('メールアドレス'), 'taro@example.com')
    await user.type(screen.getByLabelText('パスワード'), 'wrong-pass1')
    await user.click(screen.getByRole('button', { name: 'ログイン' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'メールアドレスまたはパスワードが違います',
    )
    expect(screen.getByRole('button', { name: 'ログイン' })).toBeEnabled()
  })

  it('未入力なら送信せずに項目ごとのエラーを出す', async () => {
    const api = fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
    })
    const user = userEvent.setup()
    renderApp('/login')

    await user.click(await screen.findByRole('button', { name: 'ログイン' }))

    expect(await screen.findByText('メールアドレスを入力してください')).toBeInTheDocument()
    expect(screen.getByText('パスワードを入力してください')).toBeInTheDocument()
    expect(api.count('POST /auth/login')).toBe(0)
  })

  it('パスワードの表示を切り替えられる', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
    })
    const user = userEvent.setup()
    renderApp('/login')

    const input = await screen.findByLabelText('パスワード')
    expect(input).toHaveAttribute('type', 'password')
    await user.click(screen.getByRole('button', { name: 'パスワードを表示' }))
    expect(input).toHaveAttribute('type', 'text')
  })
})

describe('S02 新規登録', () => {
  async function fillSignup(user: ReturnType<typeof userEvent.setup>) {
    await user.type(await screen.findByLabelText(/ユーザID/), 'taro_dev')
    await user.type(screen.getByLabelText(/表示名/), 'たろう')
    await user.type(screen.getByLabelText('メールアドレス'), 'taro@example.com')
    await user.type(screen.getByLabelText(/^パスワード（8文字以上/), 'passw0rd123')
    await user.type(screen.getByLabelText('パスワード（確認）'), 'passw0rd123')
  }

  it('登録すると、そのままログイン状態でタイムラインに移る', async () => {
    const api = fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
      'POST /auth/register': () => json(201, authBody()),
    })
    const user = userEvent.setup()
    renderApp('/signup')

    await fillSignup(user)
    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(await screen.findByRole('heading', { name: 'ホーム' })).toBeInTheDocument()
    const register = api.calls.find((c) => c.key === 'POST /auth/register')!
    // 確認用パスワードはサーバに送らない
    expect(bodyOf(register.init)).toEqual({
      username: 'taro_dev',
      displayName: 'たろう',
      email: 'taro@example.com',
      password: 'passw0rd123',
    })
  })

  it('ユーザIDが使われていたら、ユーザID欄の下にエラーを出す', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
      'POST /auth/register': () =>
        json(409, { code: 'USERNAME_TAKEN', message: 'このユーザIDはすでに使われています' }),
    })
    const user = userEvent.setup()
    renderApp('/signup')

    await fillSignup(user)
    await user.click(screen.getByRole('button', { name: '登録する' }))

    const input = await screen.findByLabelText(/ユーザID/)
    await screen.findByText('このユーザIDはすでに使われています')
    expect(input).toHaveAccessibleDescription('このユーザIDはすでに使われています')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('サーバの入力チェックのエラーも項目の下に出す（予約語など）', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': unauthorized,
      'POST /auth/register': () =>
        json(400, {
          code: 'VALIDATION_ERROR',
          message: '入力内容に誤りがあります',
          details: [{ field: 'username', message: 'このユーザIDは使用できません' }],
        }),
    })
    const user = userEvent.setup()
    renderApp('/signup')

    await fillSignup(user)
    await user.click(screen.getByRole('button', { name: '登録する' }))

    expect(await screen.findByText('このユーザIDは使用できません')).toBeInTheDocument()
  })
})

describe('ログアウト', () => {
  it('ログアウトするとログイン画面に移る', async () => {
    const api = fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': () => json(200, authBody()),
      'POST /auth/logout': () => new Response(null, { status: 204 }),
    })
    const user = userEvent.setup()
    renderApp('/')

    const sidebar = (await screen.findByText('RaiseTimeLine', { selector: 'aside p' }))
      .parentElement!
    await user.click(within(sidebar).getByRole('button', { name: 'ログアウト' }))

    expect(await screen.findByRole('button', { name: 'ログイン' })).toBeInTheDocument()
    expect(api.count('POST /auth/logout')).toBe(1)
  })

  it('通信に失敗しても、ログイン画面に移る', async () => {
    fakeApi({
      ...emptyTimeline,
      'POST /auth/refresh': () => json(200, authBody()),
      'POST /auth/logout': () => {
        throw new TypeError('Failed to fetch')
      },
    })
    const user = userEvent.setup()
    renderApp('/')

    const sidebar = (await screen.findByText('RaiseTimeLine', { selector: 'aside p' }))
      .parentElement!
    await user.click(within(sidebar).getByRole('button', { name: 'ログアウト' }))

    expect(await screen.findByRole('button', { name: 'ログイン' })).toBeInTheDocument()
  })
})

it('存在しない URL は 404', async () => {
  fakeApi({
    ...emptyTimeline,
    'POST /auth/refresh': unauthorized,
  })

  renderApp('/no-such-page')

  expect(await screen.findByText('ページが見つかりません')).toBeInTheDocument()
})
