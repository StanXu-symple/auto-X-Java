import type { AiReasoningEffort } from '@/types'

export const reasoningOptions: { value: AiReasoningEffort; label: string }[] = [
  { value: 'default', label: '跟随模型默认' },
  { value: 'none', label: '关闭 · none' },
  { value: 'minimal', label: '最低 · minimal' },
  { value: 'low', label: '低 · low' },
  { value: 'medium', label: '中 · medium' },
  { value: 'high', label: '高 · high' },
  { value: 'xhigh', label: '超高 · xhigh' },
  { value: 'max', label: '最大 · max' },
]
