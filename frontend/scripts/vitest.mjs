/**
 * vitest を起動するラッパー（package.json の test・test:watch から使う）。
 *
 * Windows で vitest 本体を小文字のドライブ（c:\...）のパスから読み込むと、vitest が自分自身を
 * 「c:」と「C:」の2通りで読み込んでしまい、すべてのテストが
 * 「Vitest failed to find the current suite」で失敗する（vitest-dev/vitest#11872、5.1.2 時点で未修正）。
 * npm は作業ディレクトリの表記をそのまま node_modules/.bin のパスに使うため、
 * 小文字の c:\ で開いたターミナルやエディタから npm test すると必ずこうなる。
 *
 * ここでは vitest 本体のパスを実際の表記（realpathSync.native。ドライブ文字は大文字になる）に
 * 直してから読み込む。vitest 側で修正されたら、このファイルを消して scripts を元に戻す。
 */
import { realpathSync } from 'node:fs'
import { createRequire } from 'node:module'
import { dirname, join } from 'node:path'
import { pathToFileURL } from 'node:url'

const require = createRequire(import.meta.url)
const vitestDir = dirname(require.resolve('vitest/package.json'))
const entry = realpathSync.native(join(vitestDir, 'vitest.mjs'))

await import(pathToFileURL(entry).href)
