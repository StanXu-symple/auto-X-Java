<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import StatusPill from '@/components/StatusPill.vue'
import { registryApi } from '@/services/api'
import { getErrorMessage } from '@/services/http'
import type { RegistryInstance, RegistrySnapshot } from '@/types'
import { formatDateTime } from '@/utils/format'

const snapshot = ref<RegistrySnapshot>()
const loading = ref(false)
const error = ref('')
const missingWorker = computed(() => {
  const data = snapshot.value
  return (
    data &&
    data.page === 1 &&
    data.total === data.services.length &&
    !data.services.some((service) => service.name === data.worker_name)
  )
})

function instanceKey(row: RegistryInstance) {
  return `${row.cluster}/${row.ip}/${row.port}`
}

async function load(page = 1) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    snapshot.value = await registryApi.services(page)
  } catch (cause) {
    error.value = getErrorMessage(cause, '注册中心查询失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => load())
</script>

<template>
  <div class="page-stack">
    <PageHeader
      eyebrow="NACOS / DISCOVERY"
      title="注册中心"
      description="只读查看主服务所在命名空间和分组的注册信息。"
    >
      <template #actions>
        <a-button :loading="loading" @click="load(snapshot?.page)"><ReloadOutlined />刷新</a-button>
      </template>
    </PageHeader>
    <a-alert
      v-if="error"
      type="error"
      show-icon
      :message="error"
      :description="snapshot ? '下方保留上次查询结果，并非最新状态。' : undefined"
    />
    <a-card v-if="!snapshot && loading" :bordered="false"><a-skeleton active /></a-card>
    <template v-if="snapshot">
      <div class="scope">
        <div>
          <span>命名空间</span><strong>{{ snapshot.namespace || 'public' }}</strong>
        </div>
        <div>
          <span>服务分组</span><strong>{{ snapshot.group }}</strong>
        </div>
        <div>
          <span>注册服务</span><strong>{{ snapshot.total }}</strong>
        </div>
        <div>
          <span>查询时间</span><strong>{{ formatDateTime(snapshot.queried_at) }}</strong>
        </div>
      </div>
      <a-alert
        v-if="missingWorker && !error"
        type="info"
        show-icon
        :message="`当前分组未发现 ${snapshot.worker_name}`"
        description="如需原帖截图或小红书发布，请确认执行器已启动，且命名空间和分组与主服务一致。"
      />
      <a-card v-if="!snapshot.services.length" :bordered="false">
        <a-empty
          :description="snapshot.total ? '本页已无服务，请返回上一页' : '当前分组暂无注册服务'"
        />
      </a-card>
      <a-card v-for="service in snapshot.services" :key="service.name" :bordered="false">
        <div class="service-title">
          <h2>{{ service.name }}</h2>
          <span v-if="!service.query_failed"
            >健康实例 {{ service.instances.filter((row) => row.healthy).length }} /
            {{ service.instances.length }}</span
          >
        </div>
        <a-alert
          v-if="service.query_failed"
          type="warning"
          show-icon
          message="实例查询失败，健康状态未知"
        />
        <a-empty v-else-if="!service.instances.length" description="未发现实例" />
        <a-table
          v-else
          :data-source="service.instances"
          :row-key="instanceKey"
          :pagination="false"
          :scroll="{ x: 750 }"
          size="middle"
        >
          <a-table-column title="IP 地址" data-index="ip" />
          <a-table-column title="端口" data-index="port" />
          <a-table-column title="集群" data-index="cluster" />
          <a-table-column title="健康状态" key="healthy">
            <template #default="{ record }"
              ><StatusPill
                :value="record.healthy ? 'healthy' : 'unhealthy'"
                :label="record.healthy ? '健康' : '不健康'"
            /></template>
          </a-table-column>
          <a-table-column title="启用状态" key="enabled">
            <template #default="{ record }">{{ record.enabled ? '已启用' : '已停用' }}</template>
          </a-table-column>
          <a-table-column title="权重" data-index="weight" />
          <a-table-column title="实例类型" key="ephemeral">
            <template #default="{ record }">{{ record.ephemeral ? '临时' : '持久' }}</template>
          </a-table-column>
        </a-table>
      </a-card>
      <a-pagination
        v-if="snapshot.total > snapshot.page_size || snapshot.page > 1"
        :current="snapshot.page"
        :page-size="snapshot.page_size"
        :total="snapshot.total"
        :show-size-changer="false"
        :disabled="loading"
        @change="load"
      />
    </template>
  </div>
</template>

<style scoped>
.scope {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 200px), 1fr));
  gap: var(--bento-gap);
}
.scope > div {
  padding: 18px 20px;
  border-radius: 16px;
  background: white;
}
.scope > div:first-child {
  background: var(--bento-indigo-bg);
}
.scope > div:nth-child(2) {
  background: var(--bento-mint-bg);
}
.scope strong,
.service-title h2 {
  display: block;
  font-size: 18px;
  overflow-wrap: anywhere;
  margin: 4px 0 0;
}
.service-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 16px;
}
</style>
