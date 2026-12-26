/** テストの前に、専用のバックエンドが起動しているかを確かめる。使い方: node check-backend.mjs <URL> <Gradle のタスク> */
const [url, task] = process.argv.slice(2)

try {
  const response = await fetch(`${url}/actuator/health`, { signal: AbortSignal.timeout(5000) })
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
} catch (error) {
  console.error(
    `\nバックエンド（${url}）に接続できません: ${error.message}\n` +
      `別のターミナルで起動してください: cd backend && ./gradlew ${task}\n` +
      '準備の手順は docs/11_e2e_test.md を参照してください。\n',
  )
  process.exit(1)
}
