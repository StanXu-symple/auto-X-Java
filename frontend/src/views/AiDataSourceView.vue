<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { CloudDownloadOutlined, ReloadOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { reasoningOptions } from '@/constants/ai'
import { aiDataSourceApi } from '@/services/api'
import { getErrorMessage } from '@/services/http'
import type { AiDataSourceStatus, AiReasoningEffort } from '@/types'

const busy = ref<'load' | 'fetch' | 'save' | 'test' | null>(null)
const source = ref<AiDataSourceStatus | null>(null)
const models = ref<string[]>([])
const modelError = ref('')
const form = reactive({
  name: 'OpenAI',
  base_url: 'https://api.openai.com/v1',
  api_key: '',
  model: '',
  reasoning_effort: 'default' as AiReasoningEffort,
})
const base = computed(() => form.base_url.trim().replace(/\/+$/, ''))
const canReuseKey = computed(() => source.value?.configured && base.value === source.value.base_url)
const canTest = computed(() => canReuseKey.value && !form.api_key.trim())
const options = computed(() => models.value.map((value) => ({ value })))
const filterModel = (input: string, option?: { value?: string }) =>
  input === form.model && models.value.includes(input)
    ? true
    : (option?.value?.toLowerCase().includes(input.trim().toLowerCase()) ?? false)

// 连接参数变化后丢弃旧列表，保留用户手填的模型名。
watch(
  [base, () => form.api_key],
  () => {
    models.value = []
    modelError.value = ''
  },
  { flush: 'sync' },
)

async function loadSource() {
  busy.value = 'load'
  try {
    const saved = await aiDataSourceApi.status()
    source.value = saved
    form.api_key = ''
    form.name = saved.name || 'OpenAI'
    form.base_url = saved.base_url || 'https://api.openai.com/v1'
    form.model = saved.model || ''
    form.reasoning_effort = saved.reasoning_effort || 'default'
  } catch (e) {
    message.error(getErrorMessage(e, '无法加载 AI 数据源'))
  } finally {
    busy.value = null
  }
}

async function fetchModels() {
  if (!base.value) return message.warning('请填写 Base URL')
  const key = form.api_key.trim()
  if (!key && !canReuseKey.value) return message.warning('请填写此地址对应的 API Key')
  busy.value = 'fetch'
  modelError.value = ''
  try {
    const result = await aiDataSourceApi.discoverModels({
      base_url: base.value,
      api_key: key || undefined,
    })
    models.value = result.models
    if (!form.model?.trim() && result.models.length === 1) form.model = result.models[0]!
    message.success(`已获取 ${models.value.length} 个模型`)
  } catch (e) {
    models.value = []
    modelError.value = getErrorMessage(e, '获取模型失败，可手动填写模型 ID')
  } finally {
    busy.value = null
  }
}

async function saveSource() {
  if (!form.name.trim() || !base.value || !form.model?.trim())
    return message.warning('请填写名称、Base URL 和模型')
  const key = form.api_key.trim()
  if (!key && !canReuseKey.value) return message.warning('请填写此地址对应的 API Key')
  busy.value = 'save'
  try {
    const available = models.value
    const saved = await aiDataSourceApi.save({
      ...form,
      base_url: base.value,
      api_key: key || undefined,
      protocol: 'openai_responses',
    })
    source.value = saved
    form.api_key = ''
    form.base_url = saved.base_url || base.value
    form.model = saved.model || form.model.trim()
    models.value = available
    message.success('数据源和推理强度已保存')
  } catch (e) {
    message.error(getErrorMessage(e, '保存失败'))
  } finally {
    busy.value = null
  }
}

async function testSource() {
  busy.value = 'test'
  try {
    const result = await aiDataSourceApi.test()
    models.value = result.models
    modelError.value = result.valid ? '' : result.message
    if (result.valid) message.success(result.message)
    source.value = await aiDataSourceApi.status()
  } catch (e) {
    message.error(getErrorMessage(e, '测试失败'))
  } finally {
    busy.value = null
  }
}

onMounted(loadSource)
</script>

<template>
  <div class="page-stack">
    <div class="toolbar">
      <span class="toolbar__hint">{{
        source?.configured ? `当前模型：${source.model}` : '尚未配置 AI 数据源'
      }}</span>
      <a-button :disabled="!!busy" :loading="busy === 'load'" @click="loadSource"
        ><ReloadOutlined /> 刷新配置</a-button
      >
    </div>
    <a-form :model="form" layout="vertical" :disabled="!!busy" @finish="saveSource">
      <div class="source-grid">
        <a-card title="连接设置" :bordered="false">
          <a-form-item label="名称"><a-input v-model:value="form.name" /></a-form-item>
          <a-form-item label="Base URL" extra="填写兼容接口地址，例如 https://api.openai.com/v1">
            <a-input v-model:value="form.base_url" placeholder="https://example.com/v1" />
          </a-form-item>
          <a-form-item
            label="API Key"
            :extra="
              canReuseKey
                ? '留空使用已保存的密钥，填写新值可替换。'
                : '首次配置或更换地址时需填写密钥。'
            "
          >
            <a-input-password
              v-model:value="form.api_key"
              autocomplete="new-password"
              :placeholder="canReuseKey ? '••••••••（已保存）' : '输入 API Key'"
            />
          </a-form-item>
          <a-space wrap>
            <a-button type="primary" :loading="busy === 'fetch'" @click="fetchModels"
              ><CloudDownloadOutlined /> 获取模型</a-button
            >
            <span class="muted">无需先保存</span>
          </a-space>
          <a-alert
            v-if="modelError"
            class="model-error"
            type="warning"
            show-icon
            :message="modelError"
          />
        </a-card>
        <a-card title="模型与推理" :bordered="false">
          <template #extra
            ><a-tag v-if="models.length" color="green"
              >{{ models.length }} 个可用模型</a-tag
            ></template
          >
          <a-form-item
            label="默认模型"
            :extra="
              models.length && form.model && !models.includes(form.model.trim())
                ? '该 ID 不在返回列表中，保存前请确认网关支持。'
                : '可搜索已获取的模型，也可直接输入模型 ID。'
            "
          >
            <a-auto-complete
              v-model:value="form.model"
              :options="options"
              :filter-option="filterModel"
              allow-clear
              placeholder="选择或输入模型 ID"
            />
          </a-form-item>
          <a-form-item
            label="推理强度"
            extra="与 AI 创作、智能体对话和工作流共用。可用档位取决于模型，不确定时选择「跟随模型默认」。"
          >
            <a-select v-model:value="form.reasoning_effort" :options="reasoningOptions" />
          </a-form-item>
          <a-space wrap>
            <a-button type="primary" html-type="submit" :loading="busy === 'save'"
              >保存数据源</a-button
            >
            <a-button :disabled="!canTest || !!busy" :loading="busy === 'test'" @click="testSource"
              >测试已保存连接</a-button
            >
          </a-space>
        </a-card>
      </div>
    </a-form>
  </div>
</template>

<style scoped>
.source-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}
.source-grid > * {
  min-width: 0;
}
.model-error {
  margin-top: 16px;
}
@media (max-width: 960px) {
  .source-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
