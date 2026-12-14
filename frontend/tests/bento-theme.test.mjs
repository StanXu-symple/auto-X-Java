import assert from 'node:assert/strict'
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import { test } from 'node:test'

const read = (relativePath) => readFileSync(new URL(relativePath, import.meta.url), 'utf8')

test('bento box grid design system master and three-layer tokens exist', () => {
  assert.equal(
    existsSync(new URL('../../design-system/auto-x-bento/MASTER.md', import.meta.url)),
    true,
  )
  assert.equal(
    existsSync(new URL('../../design-system/auto-x-bento/tokens.json', import.meta.url)),
    true,
  )
  const tokens = read('../src/styles/tokens.css')
  for (const expected of ['#eef0f4', '#4f46e5', '#14161c', '#fce7f3', '#d1fae5', '#e0e7ff']) {
    assert.equal(tokens.toLowerCase().includes(expected), true, `missing Bento token ${expected}`)
  }
  assert.match(tokens, /--radius-bento:\s*26px;/)
  assert.match(tokens, /--radius-pill:\s*999px;/)
})

test('ant design config provider and views adopt bento palette without legacy warm-editorial colors', () => {
  const appVue = read('../src/App.vue')
  assert.match(appVue, /colorPrimary:\s*'#4f46e5'/)
  assert.match(appVue, /colorBgLayout:\s*'#eef0f4'/)
  assert.equal(appVue.includes('#a64e35'), false)
  assert.equal(appVue.includes('#f7f7f2'), false)

  for (const folder of ['../src/components', '../src/views', '../src/layouts']) {
    const dirUrl = new URL(folder + '/', import.meta.url)
    for (const entry of readdirSync(dirUrl)) {
      if (!entry.endsWith('.vue')) continue
      const content = readFileSync(new URL(entry, dirUrl), 'utf8')
      assert.equal(
        /#a64e35|#f7f7f2|#e1e3d9|#72756c/i.test(content),
        false,
        `${entry} still contains legacy warm-editorial hex values`,
      )
    }
  }
})
