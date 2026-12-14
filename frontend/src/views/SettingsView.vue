<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { systemApi } from '@/services/api'
import { getErrorMessage } from '@/services/http'
import type { SystemSettings } from '@/types'
import PageHeader from '@/components/PageHeader.vue'
const settings = ref<SystemSettings | null>(null)
const loading = ref(false)
const saving = ref(false)
const form = reactive({ global_poll_interval_seconds: 300, max_concurrency: 5 })
const dirty = computed(
  () =>
    settings.value &&
    (settings.value.global_poll_interval_seconds !== form.global_poll_interval_seconds ||
      settings.value.max_concurrency !== form.max_concurrency),
)
async function load() {
  loading.value = true
  try {
    const value = await systemApi.settings()
    settings.value = value
    form.global_poll_interval_seconds = value.global_poll_interval_seconds
    form.max_concurrency = value.max_concurrency
  } catch (e) {
    message.error(getErrorMessage(e, '无法加载系统配置'))
  } finally {
    loading.value = false
  }
}
async function save() {
  if (
    form.global_poll_interval_seconds < 15 ||
    form.global_poll_interval_seconds > 86400 ||
    form.max_concurrency < 1 ||
    form.max_concurrency > 100
  )
    return message.warning('轮询间隔需为 15–86400 秒，并发需为 1–100')
  saving.value = true
  try {
    settings.value = await systemApi.updateSettings({ ...form })
    message.success('系统设置已保存')
  } catch (e) {
    message.error(getErrorMessage(e, '保存设置失败'))
  } finally {
    saving.value = false
  }
}
function reset() {
  if (settings.value) {
    form.global_poll_interval_seconds = settings.value.global_poll_interval_seconds
    form.max_concurrency = settings.value.max_concurrency
  }
}
onMounted(load)
</script>

<template>
  <div class="page-stack">
    <PageHeader
      eyebrow="SYSTEM / 03"
      title="系统与设置"
      description="配置系统默认轮询策略与全局并发容量"
    />
    <div class="bento-split-hero">
      <a-card title="全局轮询与并发参数" :bordered="false" :loading="loading"
        ><a-form layout="vertical"
          ><a-form-item label="默认轮询间隔"
            ><a-input-number
              v-model:value="form.global_poll_interval_seconds"
              :min="15"
              :max="86400"
              addon-after="秒"
              style="width: 100%"
            /><span class="muted"
              >建议 120–900 秒（2–15 分钟），过于频繁可能触发外部平台速率限制。</span
            ></a-form-item
          ><a-form-item label="最大并发任务数"
            ><a-input-number
              v-model:value="form.max_concurrency"
              :min="1"
              :max="100"
              style="width: 100%"
            /><span class="muted">控制同一时间正在执行的采集任务数量上限。</span></a-form-item
          ><a-space
            ><a-button type="primary" :disabled="!dirty" :loading="saving" @click="save"
              >保存配置</a-button
            ><a-button :disabled="!dirty" @click="reset">重置</a-button></a-space
          ></a-form
        ></a-card
      >

      <aside class="bento-dark-board" aria-label="当前生效策略概览">
        <div class="bento-dark-board__head">
          <b>策略运行概览</b>
          <span class="bento-live">{{ dirty ? '待保存变更' : '已同步生效' }}</span>
        </div>
        <div class="bento-dark-metrics">
          <div class="bento-dark-metric">
            <small>默认周期</small>
            <b>{{ form.global_poll_interval_seconds }}</b>
            <em>s</em>
          </div>
          <div class="bento-dark-metric">
            <small>折合分钟</small>
            <b>{{ (form.global_poll_interval_seconds / 60).toFixed(1) }}</b>
            <em>min</em>
          </div>
          <div class="bento-dark-metric">
            <small>并发槽位</small>
            <b>{{ form.max_concurrency }}</b>
            <em>workers</em>
          </div>
        </div>
        <div class="bento-dark-tasks">
          <div class="bento-dark-task">
            <span class="dot" style="background: var(--color-live-emerald)" />
            <div class="bento-dark-task__main">
              <strong>跟随全局默认的监听账号自动继承此轮询周期</strong>
              <span>单独指定了间隔的账号优先按自身配置调度</span>
            </div>
          </div>
          <div class="bento-dark-task">
            <span class="dot" style="background: var(--color-chart-primary)" />
            <div class="bento-dark-task__main">
              <strong>并发槽位基于数据库行锁与租约动态分配</strong>
              <span>修改保存后无需重启后端即可在下一调度周期生效</span>
            </div>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>
