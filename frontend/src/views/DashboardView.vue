<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ReloadOutlined, ArrowRightOutlined } from '@ant-design/icons-vue'
import { dashboardApi } from '@/services/api'
import { getErrorMessage } from '@/services/http'
import {
  formatDateTime,
  formatDuration,
  formatNumber,
  formatRelative,
  tweetTime,
} from '@/utils/format'
import type { DashboardSummary } from '@/types'
import PollingTrendChart from '@/components/PollingTrendChart.vue'
import PageHeader from '@/components/PageHeader.vue'
import MetricCard from '@/components/MetricCard.vue'
import StatusPill from '@/components/StatusPill.vue'
const summary = ref<DashboardSummary | null>(null)
const loading = ref(true)
const refreshing = ref(false)
const error = ref('')
async function load(silent = false) {
  silent ? (refreshing.value = true) : (loading.value = true)
  error.value = ''
  try {
    summary.value = await dashboardApi.summary()
  } catch (e) {
    error.value = getErrorMessage(e, '无法加载仪表盘')
  } finally {
    loading.value = false
    refreshing.value = false
  }
}
let timer: number | undefined
onMounted(() => {
  void load()
  timer = window.setInterval(() => void load(true), 60_000)
})
onBeforeUnmount(() => window.clearInterval(timer))
</script>

<template>
  <div class="page-stack">
    <PageHeader
      eyebrow="OVERVIEW / 01"
      title="仪表盘"
      description="监听采集、轮询实时脉搏与内容工作台全链路概览"
      ><template #actions
        ><RouterLink to="/agent-chat"
          ><a-button type="primary">智能体对话 <ArrowRightOutlined /></a-button></RouterLink
        ><a-button :loading="refreshing" @click="load(true)"
          ><ReloadOutlined /> 刷新数据</a-button
        ></template
      ></PageHeader
    ><a-alert
      v-if="error"
      class="error-banner"
      type="error"
      show-icon
      :message="error"
      closable
      @close="error = ''"
    /><a-spin :spinning="loading"
      ><template v-if="summary"
        ><div class="page-stack">
          <div class="metric-grid">
            <MetricCard
              label="监听账号"
              :value="summary.counts.monitored_users"
              :detail="`${summary.counts.active_users} 个正在运行`"
              accent="terracotta"
            /><MetricCard
              label="今日新推文"
              :value="summary.counts.tweets_last_24h"
              :detail="`累计 ${formatNumber(summary.counts.tweets)}`"
              accent="slate"
            /><MetricCard
              label="今日轮询"
              :value="summary.polling.runs_last_24h"
              :detail="`${summary.polling.failed_runs_last_24h} 次失败`"
              accent="ochre"
            /><MetricCard
              label="成功率"
              :value="`${Number(summary.polling.success_rate).toFixed(1)}%`"
              detail="过去 24 小时"
              accent="sage"
            />
          </div>

          <div class="bento-split-hero">
            <section class="bento-dark-board" aria-label="轮询趋势实时看板">
              <div class="bento-dark-board__head">
                <b>轮询实时脉搏</b>
                <span class="bento-live">实时更新</span>
              </div>
              <div class="bento-dark-metrics">
                <div class="bento-dark-metric">
                  <small>24h 成功执行</small>
                  <b>{{ summary.polling.successful_runs_last_24h }}</b>
                  <em>次</em>
                </div>
                <div class="bento-dark-metric">
                  <small>待调度账号</small>
                  <b>{{ summary.polling.due_users }}</b>
                </div>
                <div class="bento-dark-metric">
                  <small>已暂停账号</small>
                  <b>{{ summary.counts.paused_users }}</b>
                </div>
              </div>
              <PollingTrendChart :runs="summary.recent_runs" variant="dark" />
            </section>

            <a-card title="最近任务" :bordered="false"
              ><template #extra
                ><RouterLink to="/polling-logs" class="card-link"
                  >完整记录 <ArrowRightOutlined /></RouterLink
              ></template>
              <div v-if="summary.recent_runs.length" class="list-stack">
                <div v-for="run in summary.recent_runs.slice(0, 6)" :key="run.id" class="list-row">
                  <span class="list-row__avatar" aria-hidden="true">{{
                    (run.username || '?').slice(0, 1).toUpperCase()
                  }}</span>
                  <div class="list-row__main">
                    <strong>@{{ run.username || '未知账号' }}</strong
                    ><span
                      >{{ formatDateTime(run.started_at) }} ·
                      {{ formatDuration(run.duration_ms) }}</span
                    >
                  </div>
                  <StatusPill :value="run.status" />
                </div>
              </div>
              <a-empty v-else description="暂无任务记录"
            /></a-card>
          </div>

          <a-card title="最新采集内容" :bordered="false"
            ><template #extra
              ><RouterLink to="/tweets" class="card-link"
                >查看全部 <ArrowRightOutlined /></RouterLink
            ></template>
            <div v-if="summary.recent_tweets.length" class="list-stack">
              <div
                v-for="tweet in summary.recent_tweets.slice(0, 5)"
                :key="tweet.id"
                class="list-row"
              >
                <span class="list-row__avatar" aria-hidden="true">{{
                  (tweet.username || 'X').slice(0, 1).toUpperCase()
                }}</span>
                <div class="list-row__main">
                  <strong>@{{ tweet.username }}</strong
                  ><span>{{ tweet.text }}</span>
                </div>
                <small class="card-caption">{{ formatRelative(tweetTime(tweet)) }}</small>
              </div>
            </div>
            <a-empty v-else description="还没有采集到推文"
          /></a-card>

          <div class="bento-tri-grid">
            <RouterLink to="/accounts" class="bento-feat-card bento-feat-card--indigo">
              <div>
                <div class="bento-feat-card__icon" aria-hidden="true">
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                    stroke-linejoin="round"
                  >
                    <path d="M13 2 4.5 13.5H11L9.5 22 19 10h-6.5L13 2z" />
                  </svg>
                </div>
                <h3>极速监听与采集</h3>
                <p>管理 X 监听账号、独立轮询策略与历史动态回填范围。</p>
              </div>
              <span class="bento-feat-card__cta">配置监听账号 <ArrowRightOutlined /></span>
            </RouterLink>

            <RouterLink to="/ai-writing" class="bento-feat-card bento-feat-card--rose">
              <div>
                <div class="bento-feat-card__icon" aria-hidden="true">
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                    stroke-linecap="round"
                  >
                    <path d="M4 20V10M10 20V4M16 20v-8M22 20H2" />
                  </svg>
                </div>
                <h3>AI 创作与流程编排</h3>
                <p>沉淀作者画像、管理提示词 Skills，驱动多节点智能体自动成稿。</p>
              </div>
              <span class="bento-feat-card__cta">前往 AI 创作 <ArrowRightOutlined /></span>
            </RouterLink>

            <RouterLink to="/articles" class="bento-feat-card bento-feat-card--mint">
              <div>
                <div class="bento-feat-card__icon" aria-hidden="true">
                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                    stroke-linejoin="round"
                  >
                    <path d="M12 3l7 3v5c0 4.5-3 8.2-7 10-4-1.8-7-5.5-7-10V6l7-3z" />
                    <path d="M9 12l2 2 4-4" />
                  </svg>
                </div>
                <h3>多渠道发布对账</h3>
                <p>统一管理文章配图与原帖截图，衔接小红书笔记发布与 QQ 群投递。</p>
              </div>
              <span class="bento-feat-card__cta">管理文章分发 <ArrowRightOutlined /></span>
            </RouterLink>
          </div></div></template
    ></a-spin>
  </div>
</template>
