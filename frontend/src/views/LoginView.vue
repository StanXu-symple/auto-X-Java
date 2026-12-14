<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRightOutlined } from '@ant-design/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getErrorMessage } from '@/services/http'
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const error = ref('')
const form = reactive({ username: '', password: '' })
async function submit() {
  if (loading.value) return
  error.value = ''
  if (!form.username.trim() || !form.password) {
    error.value = '请输入用户名和密码'
    return
  }
  loading.value = true
  try {
    await auth.login({ username: form.username.trim(), password: form.password })
    const target = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    await router.replace(
      target.startsWith('/') && !target.startsWith('//') && !target.startsWith('/login')
        ? target
        : '/dashboard',
    )
  } catch (e) {
    error.value = getErrorMessage(e, '用户名或密码错误')
  } finally {
    loading.value = false
  }
}
</script>
<template>
  <main class="login-page">
    <div class="login-bento-grid">
      <section class="login-showcase" aria-label="产品能力概览">
        <div class="login-hero-tile">
          <div class="brand-lockup">
            <span class="brand-mark" aria-hidden="true">AX</span>
            <div><strong>Auto-X</strong><small>BENTO WORKSPACE</small></div>
          </div>
          <div>
            <span class="page-eyebrow">
              <svg viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
                <path d="M8 1.5 9.8 6.2 14.5 8 9.8 9.8 8 14.5 6.2 9.8 1.5 8 6.2 6.2 8 1.5z" />
              </svg>
              LESS NOISE · MORE SIGNAL
            </span>
            <h1>让每一条重要信号，<br />先被<em>精准看见</em></h1>
            <p>
              采集、创作与多渠道分发收进同一个便当盒工作台。AI
              帮你追踪动态、编排智能体流程、核对发布结果。
            </p>
          </div>
        </div>

        <div class="bento-dark-board">
          <div class="bento-dark-board__head">
            <b>全链路情报工作流</b>
            <span class="bento-live">实时引擎</span>
          </div>
          <div class="bento-dark-metrics">
            <div class="bento-dark-metric">
              <small>监听与采集</small>
              <b>X 多源</b>
              <em>动态轮询</em>
            </div>
            <div class="bento-dark-metric">
              <small>创作与编排</small>
              <b>Agent</b>
              <em>SSE 流式</em>
            </div>
            <div class="bento-dark-metric">
              <small>跨端分发</small>
              <b>双渠道</b>
              <em>自动对账</em>
            </div>
          </div>
          <div class="bento-dark-tasks">
            <div class="bento-dark-task">
              <span class="dot" style="background: var(--color-live-emerald)" />
              <div class="bento-dark-task__main">
                <strong>X 官方 API / twscrape 采集与原帖截图</strong>
              </div>
              <span class="edition-mark">COLLECT</span>
            </div>
            <div class="bento-dark-task">
              <span class="dot" style="background: var(--color-chart-primary)" />
              <div class="bento-dark-task__main">
                <strong>Skills 提示词编排、小红书与 QQ 群自动投递</strong>
              </div>
              <span class="edition-mark">CONNECT</span>
            </div>
          </div>
        </div>

        <div class="login-mini-feats">
          <div class="login-mini-feat" style="background: var(--bento-indigo-bg)">
            <strong>高频动态捕捉</strong>
            <span>独立轮询间隔与历史回填</span>
          </div>
          <div class="login-mini-feat" style="background: var(--bento-rose-bg)">
            <strong>智能体工作台</strong>
            <span>引用推文与节点流式成稿</span>
          </div>
          <div class="login-mini-feat" style="background: var(--bento-mint-bg)">
            <strong>可靠分发对账</strong>
            <span>小红书图文与 QQ 定时推送</span>
          </div>
        </div>
      </section>

      <section class="login-panel" aria-labelledby="login-title">
        <div class="login-form-card">
          <div class="brand-lockup login-mobile-brand">
            <span class="brand-mark" aria-hidden="true">AX</span>
            <div><strong>Auto-X</strong><small>BENTO WORKSPACE</small></div>
          </div>
          <span class="page-eyebrow">
            <svg viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
              <path d="M8 1.5 9.8 6.2 14.5 8 9.8 9.8 8 14.5 6.2 9.8 1.5 8 6.2 6.2 8 1.5z" />
            </svg>
            YOUR WORKSPACE · READY
          </span>
          <h2 id="login-title">欢迎回来</h2>
          <p>登录管理员工作空间，继续编排你的内容情报流。</p>
          <a-alert v-if="error" type="error" :message="error" show-icon class="error-banner" />
          <a-form :model="form" layout="vertical" @finish="submit">
            <a-form-item label="用户名" name="username"
              ><a-input
                v-model:value="form.username"
                size="large"
                autocomplete="username"
                placeholder="输入管理员用户名"
                aria-label="用户名"
            /></a-form-item>
            <a-form-item label="密码" name="password"
              ><a-input-password
                v-model:value="form.password"
                size="large"
                autocomplete="current-password"
                placeholder="输入登录密码"
                aria-label="密码"
            /></a-form-item>
            <a-button html-type="submit" type="primary" size="large" :loading="loading"
              >进入工作空间 <ArrowRightOutlined
            /></a-button>
          </a-form>
          <div class="login-note">Auto-X · Collect · Create · Connect</div>
        </div>
      </section>
    </div>
  </main>
</template>
