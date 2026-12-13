import assert from 'node:assert/strict'
import { existsSync, mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { after, test } from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { compileScript, parse } from '@vue/compiler-sfc'
import { createRenderer, h, nextTick, ref } from 'vue'
import 'vue-router'
import ts from 'typescript'

// 验证首版去监控化与单服务代理配置契约
const tmpRoot = new URL('../node_modules/.tmp/', import.meta.url)
mkdirSync(tmpRoot, { recursive: true })
const directory = mkdtempSync(fileURLToPath(new URL('no-monitoring-', tmpRoot)))

const compile = (source) =>
  ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext },
  }).outputText

const routerPath = `${directory}/router.mjs`
writeFileSync(
  routerPath,
  compile(readFileSync(new URL('../src/router/index.ts', import.meta.url), 'utf8'))
    .replace('createWebHistory', 'createMemoryHistory as createWebHistory')
    .replace(
      /^import .+ from ['"]@\/stores\/auth['"];?$/m,
      'const useAuthStore = () => ({ isAuthenticated: true });',
    )
    .replaceAll('import.meta.env.BASE_URL', '"/"')
    .replaceAll('import.meta.env.DEV', 'false')
    .replace(/\(\) => import\('[^']+'\)/g, '() => Promise.resolve({ render: () => null })'),
)

const navPath = `${directory}/ConsoleNavigation.mjs`
const navDescriptor = parse(
  readFileSync(new URL('../src/components/ConsoleNavigation.vue', import.meta.url), 'utf8'),
).descriptor
writeFileSync(
  navPath,
  compile(compileScript(navDescriptor, { id: 'nav-test' }).content)
    .replace(
      /^import .+ from ['"]vue-router['"];?$/m,
      'const useRoute = () => ({ path: "/dashboard" });',
    )
    .replace(/^import\s+\{([^}]+)\}\s+from\s+['"]@ant-design\/icons-vue['"];?$/m, (_line, icons) =>
      icons
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean)
        .map((icon) => `const ${icon} = null;`)
        .join('\n'),
    ),
)

const dashboardPath = `${directory}/DashboardView.mjs`
const dashboardDescriptor = parse(
  readFileSync(new URL('../src/views/DashboardView.vue', import.meta.url), 'utf8'),
).descriptor
writeFileSync(
  dashboardPath,
  compile(compileScript(dashboardDescriptor, { id: 'dashboard-test' }).content).replace(
    /^import\s+.+?\s+from\s+['"]([^'"]+)['"];?$/gm,
    (line, module) => {
      if (module === 'vue') return line
      if (module === '@ant-design/icons-vue')
        return 'const ReloadOutlined = null; const ArrowRightOutlined = null;'
      if (module === '@/services/api')
        return 'const dashboardApi = { summary: () => globalThis.dashboardSummaryMock() };'
      if (module === '@/services/http')
        return 'const getErrorMessage = (e, fallback) => e?.message || fallback;'
      if (module === '@/utils/format')
        return 'const formatDateTime = String; const formatDuration = String; const formatNumber = String; const formatRelative = String; const tweetTime = () => "";'
      if (module.endsWith('.vue'))
        return line.replace(/^import\s+([\w$]+)\s+from.+$/, 'const $1 = null;')
      throw new Error(`Unexpected import ${module}`)
    },
  ),
)

const originalDocument = globalThis.document
globalThis.document = { title: '' }

after(() => {
  if (originalDocument === undefined) delete globalThis.document
  else globalThis.document = originalDocument
  delete globalThis.dashboardSummaryMock
  rmSync(directory, { recursive: true, force: true })
})

test('removed monitoring view files do not exist', () => {
  assert.equal(
    existsSync(new URL('../src/views/RuntimeMonitoringView.vue', import.meta.url)),
    false,
  )
  assert.equal(existsSync(new URL('../src/views/RuntimeLogsView.vue', import.meta.url)), false)
})

test('router resolves /monitoring and /runtime-logs to not-found', async () => {
  const { default: router } = await import(pathToFileURL(routerPath).href)
  await router.push('/monitoring')
  await router.isReady()
  assert.equal(router.currentRoute.value.name, 'not-found')

  await router.push('/runtime-logs')
  assert.equal(router.currentRoute.value.name, 'not-found')
})

test('sidebar navigation excludes monitoring and runtime-logs entries', async (t) => {
  const { default: ConsoleNavigation } = await import(pathToFileURL(navPath).href)
  ConsoleNavigation.render = () => null
  const renderer = createRenderer({
    createElement: () => ({}),
    createText: () => ({}),
    createComment: () => ({}),
    insert() {},
    remove() {},
    setText() {},
    setElementText() {},
    patchProp() {},
    parentNode: () => null,
    nextSibling: () => null,
  })
  const instance = ref()
  const app = renderer.createApp({ render: () => h(ConsoleNavigation, { ref: instance }) })
  app.mount({})
  t.after(() => app.unmount())
  const paths = instance.value.$.setupState.groups.flatMap((group) =>
    group.items.map((item) => item.path),
  )
  assert.equal(paths.includes('/dashboard'), true)
  assert.equal(paths.includes('/monitoring'), false)
  assert.equal(paths.includes('/runtime-logs'), false)
})

test('dashboard loads summary cleanly without server metrics field', async (t) => {
  const originalWindow = globalThis.window
  globalThis.window = { setInterval: () => 1, clearInterval: () => {} }
  globalThis.dashboardSummaryMock = async () => ({
    generated_at: '2026-01-01T00:00:00Z',
    counts: {
      monitored_users: 3,
      active_users: 2,
      paused_users: 1,
      tweets: 120,
      tweets_last_24h: 15,
    },
    polling: {
      runs_last_24h: 48,
      successful_runs_last_24h: 47,
      failed_runs_last_24h: 1,
      success_rate: 97.9,
      due_users: 0,
    },
    recent_tweets: [],
    recent_runs: [],
  })

  const { default: DashboardView } = await import(pathToFileURL(dashboardPath).href)
  DashboardView.render = () => null
  const renderer = createRenderer({
    createElement: () => ({}),
    createText: () => ({}),
    createComment: () => ({}),
    insert() {},
    remove() {},
    setText() {},
    setElementText() {},
    patchProp() {},
    parentNode: () => null,
    nextSibling: () => null,
  })
  const instance = ref()
  const app = renderer.createApp({ render: () => h(DashboardView, { ref: instance }) })
  app.mount({})
  t.after(() => {
    app.unmount()
    if (originalWindow === undefined) delete globalThis.window
    else globalThis.window = originalWindow
  })
  await new Promise((resolve) => setImmediate(resolve))
  await nextTick()
  assert.equal(instance.value.$.setupState.error, '')
  assert.equal(instance.value.$.setupState.summary.counts.monitored_users, 3)
})
