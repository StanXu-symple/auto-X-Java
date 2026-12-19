import assert from 'node:assert/strict'
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { after, test } from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { Form } from 'ant-design-vue'
import { compileScript, compileTemplate, parse } from '@vue/compiler-sfc'
import { createRenderer, h, nextTick, ref } from 'vue'
import ts from 'typescript'

const tmpRoot = new URL('../node_modules/.tmp/', import.meta.url)
mkdirSync(tmpRoot, { recursive: true })
const directory = mkdtempSync(fileURLToPath(new URL('data-sources-', tmpRoot)))
const routerPath = `${directory}/router.mjs`
const viewPath = `${directory}/DataSourcesView.mjs`
const compile = (source) =>
  ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext },
  }).outputText

writeFileSync(
  routerPath,
  compile(readFileSync(new URL('../src/router/index.ts', import.meta.url), 'utf8'))
    .replace('createWebHistory', 'createMemoryHistory as createWebHistory')
    .replace(
      /^import .+ from ['"]@\/stores\/auth['"];?$/m,
      'const useAuthStore = () => globalThis.dataSourcesAuth;',
    )
    .replaceAll('import.meta.env.BASE_URL', '"/"')
    .replaceAll('import.meta.env.DEV', 'false')
    .replace(/\(\) => import\('[^']+'\)/g, '() => Promise.resolve({ render: () => null })'),
)
const viewSource = readFileSync(
  new URL('../src/views/DataSourcesView.vue', import.meta.url),
  'utf8',
)
writeFileSync(
  viewPath,
  compile(compileScript(parse(viewSource).descriptor, { id: 'data-sources-test' }).content).replace(
    /^import ([\w$]+) from ['"][^'"]+\.vue['"];?$/gm,
    'const $1 = null;',
  ),
)
const { default: DataSourcesView } = await import(pathToFileURL(viewPath).href)
DataSourcesView.render = () => null
const renderer = createRenderer({
  createElement: () => ({}),
  createText: () => ({}),
  createComment: () => ({}),
  insert() {},
  remove() {},
  setText() {},
  setElementText() {},
  patchProp(el, key, _prev, value) {
    el[key] = value
  },
  parentNode: () => null,
  nextSibling: () => null,
})
let routerId = 0
const originalDocument = globalThis.document
globalThis.document = { title: '' }
globalThis.dataSourcesAuth = { isAuthenticated: true }
after(() => {
  if (originalDocument === undefined) delete globalThis.document
  else globalThis.document = originalDocument
  delete globalThis.dataSourcesAuth
  rmSync(directory, { recursive: true, force: true })
})

async function routerAt(path) {
  const { default: router } = await import(`${pathToFileURL(routerPath).href}?test=${++routerId}`)
  await router.push(path)
  await router.isReady()
  return router
}

test('old data source links redirect to the matching tab while preserving query and hash', async () => {
  for (const [path, tab] of [
    ['/x-authorization', 'x'],
    ['/xhs', 'xhs'],
    ['/ai-data-source', 'ai'],
  ]) {
    const router = await routerAt(`${path}?tab=obsolete&filter=one&filter=two#connection`)
    assert.equal(router.currentRoute.value.path, '/data-sources')
    assert.deepEqual(router.currentRoute.value.query, { tab, filter: ['one', 'two'] })
    assert.equal(router.currentRoute.value.hash, '#connection')
    assert.equal(router.currentRoute.value.meta.title, '数据源')
  }
})

test('former AI writing data source tabs open the new AI tab', async () => {
  for (const tab of ['source', 'data-source']) {
    const router = await routerAt(`/ai-writing?tab=${tab}&from=task#connection`)
    assert.equal(router.currentRoute.value.fullPath, '/data-sources?tab=ai&from=task#connection')
  }
  const router = await routerAt('/ai-writing?tab=tasks')
  await router.push('/ai-writing?tab=source')
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?tab=ai')
})

test('legacy named routes remain valid for integrations and bookmarks', async () => {
  const router = await routerAt('/dashboard')
  await router.push({ name: 'xhs', query: { from: 'article' }, hash: '#publish' })
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?from=article&tab=xhs#publish')
  await router.push({ name: 'x-authorization', query: { from: 'settings' } })
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?from=settings&tab=x')
})

test('tab selection follows URL navigation and preserves unrelated URL state when switching', async (t) => {
  const router = await routerAt('/data-sources?tab=xhs&from=settings#connection')
  const instance = ref()
  const app = renderer.createApp({ render: () => h(DataSourcesView, { ref: instance }) })
  app.use(router)
  app.mount({})
  t.after(() => app.unmount())
  const state = instance.value.$.setupState
  assert.equal(state.tab, 'xhs')
  state.changeTab('x')
  await new Promise((resolve) => setImmediate(resolve))
  await nextTick()
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?tab=x&from=settings#connection')
  assert.equal(state.tab, 'x')
  await router.push('/data-sources?tab=xhs')
  assert.equal(state.tab, 'xhs')
  state.changeTab('ai')
  await new Promise((resolve) => setImmediate(resolve))
  await nextTick()
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?tab=ai')
  assert.equal(state.tab, 'ai')
  await router.push('/data-sources?tab=ai&from=task#connection')
  state.changeTab('xhs')
  await new Promise((resolve) => setImmediate(resolve))
  await nextTick()
  assert.equal(router.currentRoute.value.fullPath, '/data-sources?tab=xhs&from=task#connection')
  await router.push('/data-sources?tab=unknown')
  assert.equal(state.tab, 'x')
  await router.push('/data-sources')
  assert.equal(state.tab, 'x')
})

test('authentication still protects merged and legacy data source routes', async () => {
  globalThis.dataSourcesAuth.isAuthenticated = false
  try {
    const router = await routerAt('/xhs?from=article#publish')
    assert.equal(router.currentRoute.value.path, '/login')
    assert.equal(
      router.currentRoute.value.query.redirect,
      '/data-sources?from=article&tab=xhs#publish',
    )
    await router.push('/ai-writing?tab=source&from=task#connection')
    assert.equal(router.currentRoute.value.path, '/login')
    assert.equal(
      router.currentRoute.value.query.redirect,
      '/data-sources?tab=ai&from=task#connection',
    )
  } finally {
    globalThis.dataSourcesAuth.isAuthenticated = true
  }
})

test('AI 数据源可先获取模型再保存，切换地址后不复用旧密钥', async (t) => {
  const path = `${directory}/AiDataSourceView.mjs`
  const view = readFileSync(new URL('../src/views/AiDataSourceView.vue', import.meta.url), 'utf8')
  const { descriptor } = parse(view)
  const compiled = compileScript(descriptor, { id: 'ai-source' })
  const script = compile(compiled.content)
  // 保留真实表单的提交与校验逻辑，其余控件无需浏览器环境。
  const template = compileTemplate({
    source: descriptor.template.content,
    filename: 'AiDataSourceView.vue',
    id: 'ai-source',
    compilerOptions: { bindingMetadata: compiled.bindings },
  })
  writeFileSync(`${directory}/source-template.mjs`, template.code)
  writeFileSync(
    path,
    script.replace(/^import .+ from ['"](?!vue['"]).+['"];?$/gm, '') +
      `\nconst aiDataSourceApi = globalThis.mockAiSource
       const message = { success() {}, warning() {}, error(e) { throw Error(e) } }
       const getErrorMessage = e => e.message
       const CloudDownloadOutlined = () => null, ReloadOutlined = () => null, reasoningOptions = []`,
  )
  const requests = []
  let saved
  globalThis.mockAiSource = {
    status: async () => ({ configured: false, reasoning_effort: 'medium' }),
    discoverModels: async (body) => {
      requests.push(body)
      return { models: ['example'] }
    },
    save: async (body) => {
      saved = body
      return { configured: true, model: body.model, base_url: body.base_url }
    },
  }
  t.after(() => delete globalThis.mockAiSource)
  const { default: View } = await import(pathToFileURL(path).href)
  View.render = (await import(pathToFileURL(`${directory}/source-template.mjs`).href)).render
  const instance = ref()
  const app = renderer.createApp({ render: () => h(View, { ref: instance }) })
  app.component('a-form', Form)
  for (const tag of [
    'card',
    'button',
    'input',
    'input-password',
    'space',
    'form-item',
    'tag',
    'auto-complete',
    'select',
    'alert',
  ]) {
    app.component(`a-${tag}`, () => null)
  }
  app.mount({})
  t.after(() => app.unmount())
  await nextTick()
  const state = instance.value.$.setupState
  assert.equal(state.form.reasoning_effort, 'medium')
  state.form.base_url = 'https://example.com/v1/'
  state.form.api_key = 'test-key'
  await state.fetchModels()
  assert.deepEqual(requests, [{ base_url: 'https://example.com/v1', api_key: 'test-key' }])
  assert.equal(saved, undefined)
  assert.equal(state.form.model, 'example')
  state.form.reasoning_effort = 'high'
  await nextTick()
  const form = instance.value.$.subTree.children.find((node) => node.type === Form)
  form.el.onSubmit({ preventDefault() {}, stopPropagation() {} })
  await new Promise((resolve) => setImmediate(resolve))
  assert.equal(saved.reasoning_effort, 'high')
  assert.equal(state.form.api_key, '')
  await state.fetchModels()
  assert.equal(requests[1].api_key, undefined)
  state.form.base_url = 'https://other.example.com/v1'
  assert.equal(state.options.length, 0)
  await state.fetchModels()
  assert.equal(requests.length, 2)
})
