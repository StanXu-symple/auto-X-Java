# Design System Master File — Auto-X-Java (Bento Box Grid · 便当盒网格)

> **LOGIC:** 构建或修改页面与组件时，先检索 `design-system/auto-x-bento/pages/[page-name].md`。若存在单页覆盖规则则优先应用，否则严格遵循本主规范文件。

---

**Project:** Auto-X-Java (X Sentinel 内容情报工作台)  
**Style ID:** `bento-box-grid`（便当盒网格 / Bento Box Grid）  
**Stack:** Vue 3 + TypeScript + Vite + Pinia + Ant Design Vue 4  

---

## 一、核心视觉基调（卡片拼贴 · 大圆角 · 深浅混搭）

1. **冷灰画布托盘（`#EEF0F4`）**：页面与工作区底色统一采用冷灰托盘色 `#EEF0F4`，让各模块通过圆角卡片与 `14px–16px` 紧凑间距自然拼贴成便当盒网格，不再依赖传统后台密集的通栏分割线。
2. **大圆角层级规范**：
   - 一级便当盒容器卡片（Hero 头卡、数据主卡、黑曜石看板、工作台主面板）：`26px`（移动端 `22px`）
   - 二级弹窗与中型内嵌容器：`20px`
   - 三级指标子卡（Metric Sub-Tile）：`16px`
   - 四级列表项、图标底盒、输入胶囊块：`13px`
   - 品牌徽标方块：`10px`
   - 按钮、状态标签、筛选胶囊、徽章：`999px`（全胶囊形态）
3. **深浅混搭（Light / Obsidian / Pastel Trio）**：
   - **纯白主卡（`#FFFFFF`）**：承载高密度表格、表单、对话流与列表内容，保证阅读清晰度与 4.5:1 以上对比度。
   - **黑曜石深色看板（`#14161C` + 内嵌 `#22242E` + 状态胶囊 `#2E3040`）**：用于实时轮询脉搏、核心遥测看板、登录页全链路能力展示、系统运行策略卡，搭配翡翠绿实时指示灯 `#34D399` 及靛紫 `#6366F1` / 玫粉 `#F472B6` 趋势图。
   - **低饱和粉彩功能/指标卡**：
     - 靛紫卡：`#E0E7FF`（图标底盒 `#FFFFFF` + 图标 `#4F46E5` + 深色主字 `#14161C`）
     - 玫粉卡：`#FCE7F3`（图标底盒 `#FFFFFF` + 图标 `#DB2777` + 深色主字 `#14161C`）
     - 薄荷绿卡：`#D1FAE5`（图标底盒 `#FFFFFF` + 图标 `#059669` + 深色主字 `#14161C`）
     - 暖琥珀卡：`#FEF3C7`（图标底盒 `#FFFFFF` + 图标 `#D97706` + 深色主字 `#14161C`）

---

## 二、三层令牌速查（Primitive → Semantic → Component）

| 语义角色 | 色值 / 尺寸 | CSS 变量 | 用途说明 |
| :--- | :--- | :--- | :--- |
| 画布背景 | `#EEF0F4` | `--color-bg-canvas` / `--canvas` | 全局便当盒托盘背景 |
| 卡片纯白表面 | `#FFFFFF` | `--color-surface` / `--paper` | 标准便当盒白卡 |
| 次级浅灰填充 | `#F5F6FA` | `--color-surface-subtle` / `--paper-soft` | 列表行底、表头、输入框微底 |
| 黑曜石深色卡 | `#14161C` | `--color-surface-dark` | 深色混搭看板、品牌方块 |
| 深色内嵌子卡 | `#22242E` | `--color-surface-dark-elevated` | 深色看板内指标块与任务项 |
| 品牌主色（靛蓝） | `#4F46E5` | `--color-primary` / `--accent` | 主按钮、激活态、焦点环、高亮字 |
| 品牌浅底 | `#EEF2FF` | `--color-primary-soft` / `--accent-soft` | 徽章底色、侧栏选中胶囊底色 |
| 主文字色 | `#14161C` | `--color-ink` / `--ink` | 标题与正文主色 |
| 次级文字色 | `#5A5F6E` | `--color-muted` / `--muted` | 辅助说明（白底对比度 6.4:1） |
| 线框色 | `#D6D9E2` | `--color-border` / `--line` | 次按钮描边与输入边框 |
| 一级卡片圆角 | `26px` | `--radius-bento` | 便当盒大卡片圆角 |
| 子块圆角 | `16px` / `13px` | `--radius-tile` / `--radius-item` | 指标块、图标盒、列表项 |
| 胶囊圆角 | `999px` | `--radius-pill` | 按钮、标签、徽章 |

---

## 三、字体与排版规范

- **中英无衬线主字体**：`"Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif`
- **等宽数据字体**：`"JetBrains Mono", "SFMono-Regular", Consolas, "Liberation Mono", monospace`
- **字重层级**：页面主标题 `800–900`（紧凑字距 `-0.02em`），卡片标题与主按钮 `700`，导航与表单标签 `600`，正文 `400–500`；所有统计指标强制开启 `font-variant-numeric: tabular-nums`。

---

## 四、反模式与交付核对清单（Pre-Delivery Checklist）

- [x] 严禁在业务组件 `<style scoped>` 中散落硬编码色值，统一引用 `tokens.css` 语义变量
- [x] 严禁使用 Emoji 充当结构性 UI 图标，统一使用矢量 SVG 或 `@ant-design/icons-vue`
- [x] 正文与辅助文本在浅色卡（`#FFFFFF` / `#EEF0F4`）、粉彩卡及深色卡（`#14161C` / `#22242E`）上均满足 WCAG AA 4.5:1 对比度
- [x] 所有可点击控件具备 `cursor: pointer`、清晰的 `:focus-visible` 焦点环及平滑过渡（尊重 `prefers-reduced-motion`）
- [x] 响应式断点（`1180px` / `860px` / `600px`）下便当盒网格自动由多列折叠为双列与单列，无移动端横向溢出
