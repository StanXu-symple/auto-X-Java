<script setup lang="ts">
import { RouterView } from 'vue-router'
import zhCN from 'ant-design-vue/es/locale/zh_CN'
import type { ThemeConfig } from 'ant-design-vue/es/config-provider/context'

const theme: ThemeConfig = {
  token: {
    colorPrimary: '#4f46e5',
    colorInfo: '#4f46e5',
    colorSuccess: '#059669',
    colorWarning: '#d97706',
    colorError: '#dc2626',
    colorText: '#14161c',
    colorTextSecondary: '#5a5f6e',
    colorBgBase: '#ffffff',
    colorBgLayout: '#eef0f4',
    colorBorder: '#d6d9e2',
    colorBorderSecondary: '#e5e8f0',
    borderRadius: 12,
    borderRadiusLG: 22,
    borderRadiusSM: 8,
    fontFamily:
      '"Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif',
    fontSize: 14,
    controlHeight: 38,
  },
  components: {
    Button: {
      borderRadius: 999,
      borderRadiusLG: 999,
      borderRadiusSM: 999,
    },
    Card: {
      borderRadiusLG: 26,
    },
    Modal: {
      borderRadiusLG: 26,
    },
    Input: {
      borderRadius: 12,
      borderRadiusLG: 14,
    },
    Select: {
      borderRadius: 12,
      borderRadiusLG: 14,
    },
  },
}
</script>

<template>
  <a-config-provider :locale="zhCN" :theme="theme">
    <RouterView />
  </a-config-provider>
</template>
