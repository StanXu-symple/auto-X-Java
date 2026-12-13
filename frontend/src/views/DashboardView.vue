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
    <PageHeader eyebrow="OVERVIEW / 01" title="仪表盘" description="监控任务与系统运行概览"
      ><template #actions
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
          <a-card title="轮询趋势" :bordered="false"
            ><template #extra><span class="card-caption">最近轮询记录</span></template
            ><PollingTrendChart :runs="summary.recent_runs"
          /></a-card>
          <div class="two-column">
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
                  <div class="list-row__main">
                    <strong>@{{ tweet.username }}</strong
                    ><span>{{ tweet.text }}</span>
                  </div>
                  <small class="muted">{{ formatRelative(tweetTime(tweet)) }}</small>
                </div>
              </div>
              <a-empty v-else description="还没有采集到推文" /></a-card
            ><a-card title="最近任务" :bordered="false"
              ><div v-if="summary.recent_runs.length" class="list-stack">
                <div v-for="run in summary.recent_runs.slice(0, 6)" :key="run.id" class="list-row">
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
              <a-empty v-else description="暂无任务记录" /><RouterLink
                to="/polling-logs"
                class="card-link"
                >查看完整记录 <ArrowRightOutlined /></RouterLink
            ></a-card>
          </div></div></template
    ></a-spin>
  </div>
</template>
