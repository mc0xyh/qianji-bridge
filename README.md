# 钱迹桥 qianji-bridge

接收系统图片分享，通过 AI 视觉模型识别账单信息，按钱迹官方自动化记账协议生成 `qianji://publicapi/addbill` deeplink 自动记账的 Android 应用。

基于 **Jetpack Compose + Miuix `0.9.5-rc07`（含 Glass 材质与 `miuix-nav` 跟手转场）** 构建，贴合 Xiaomi HyperOS 原生视觉与物理交互手感。

---

## 工作流程

```text
相册 / 微信 / 支付宝 截图 → 系统「分享」→ ShareReceiveActivity
  → 立即弹出进度通知（Android 16+ 支持 Live Update 状态条）
  → 后台 IO 拷贝图片至私有缓存（防止临时 URI 权限失效）
  → 写入「识别中」历史记录并启动 RecognitionService（shortService）
  → 保存 1024px 缩略图 + 原图 Base64 直传（魔数探测 MIME）
  → models.dev 视觉能力预检（确认不支持图片的模型直接拦截）
  → 调用 OpenAI 兼容 /chat/completions 接口提取账单 JSON
  → 按设置执行分类/账户清单匹配与默认账本/资产填充
  → 组装钱迹 deeplink 并经 MainActivity 前台两跳发送（避开 Android 10+ 后台启动限制）
  → 真实回写历史记录状态（仅在调用成功后标记「已发送」）并清理临时原图缓存
```

---

## 核心功能

### 1. 分享即记账 & 后台识别
- 注册系统 `ACTION_SEND`（`image/*`）分享目标，分享后立即返回发送方 App。
- 支持 Android 16+ Live Update 实时通知进度与短状态标签。
- 识别失败或检测到图片疑似未被模型接收（`imageSuspect`）时，自动阻断自动发送并保留 `PENDING` / `FAILED` 态与截图缩略图，引导点击进入账单详情页人工核对。

### 2. 首页历史记录（`HistoryPage`）
- 顶部概览卡片：实时汇总 **今日支出 / 累计记录 / 待处理**（待处理 > 0 时高亮提示）。
- 按自然日自动分组（**今天 / 昨天 / MM月dd日**），三栏式卡片展示截图缩略图（无图显示账单类型首字底衬）、分类主标题、备注/账户/时间副信息、带符号收支金额与状态胶囊。
- 存在「识别中」记录时仅在页面可见且前台状态下自动刷新。

### 3. 账单详情与手动记账（`EditBillPage`）
- 由首页卡片通过 **`miuix-nav` `NavTransitions.expansion()`** 平滑展开，支持左边缘右滑跟手返回；透传 `initialRecord` 确保首帧直出无闪白。
- Hero 卡片集成状态徽标、可点击放大的截图预览、`TabRowWithContour` 等宽五类分段切换（**支出 / 收入 / 转账 / 还款 / 报销**）与大号 `¥` 金额输入。
- 表单快捷化：**分类**点击「选择」弹出按一级分类分组、支持搜索的 `GlassBottomSheet`；**账户**提供横向快捷标签；**时间**旁一键填入「现在」。
- **AI 识别详情**折叠卡片：分栏展示 `图片 | 输入 | 输出 | 总计` 指标，平滑展开查看模型原始返回 JSON。
- 右下角 **`GlassFloatingActionButton`** 发送到钱迹；发送前校验参数并遵循 3 秒限频保护，真实校验启动结果后才回写 `SENT` / `FAILED`。

### 4. AI 服务与模型选择（`SettingsPage` / `PickerSheets`）
- 支持任意 OpenAI 兼容接口（Base URL / API Key / 模型名 / 思考强度均可配置，支持自定义服务商）。
- 服务商与模型列表实时拉取自 [models.dev](https://models.dev)（内存 + 磁盘 + 内置离线快照 `models_dev_fallback.json` 三层缓存）。
- 模型选择页结合 `models.dev` 自动标注视觉能力并排序：**`支持图片`（绿，置顶）→ `未知`（灰，兼容自定义中转，保留可选）→ `不支持图片`（红，置灰不可选）**。
- 服务商与模型图标使用 [lobehub icons](https://lobehub.com/zh/icons) SVG，优先加载彩色版（`-color.svg`），无彩色版自动回退单色版，再失败回退首字母圆角头像。
- 内置 **测试连接**、**视觉自检**（使用内置测试图 `vision_test.png` 验证模型能否真实读图及 token 用量）、**完整 System Prompt 编辑器**。

### 5. 分类与账户管理（`MappingEditorPage`）
- **管理分类**：按一级分类自动分组的折叠卡片 + 二级分类紧凑 `FlowRow` 灰底标签网格，卡片头等高且支持一键 `+` 添加子分类、全部收起/展开、实时搜索；双字段弹窗支持快捷点选已有大类，自动将 ` · ` 归一化为钱迹 `/::/` 格式。
- **管理账户**：简洁平铺列表，支持点击编辑、批量导入（实时预览新增与跳过重复数量）、一键复制全部、清空确认。
- 两页均采用 **`GlassFloatingActionButton`** 添加、顶栏 **`GlassIconDropdownMenu`** 聚合批量操作、以及删除后 **`Snackbar` 一键撤销**（恢复至原位置）。

---

## 钱迹协议接入说明

使用钱迹 Android 官方自动化记账接口 `qianji://publicapi/addbill`，完整文档见：
<https://docs.qianjiapp.com/plugin/auto_tasker.html>

本项目已严格对齐以下官方规则：
- **前置条件**：钱迹需已安装并登录；客户端 **3 秒内限提交一次**自动记账（应用内已做限频保护与提醒）。
- **金额与优惠券 / 手续费语义**：
  - 开启「识别优惠券」且有优惠时：`money` 必须**包含** `coupon`（如原价 25、红包抵扣 5、实付 20 → `money=25&coupon=5`），且 `coupon <= money`。
  - 关闭「识别优惠券」时：`money` 直接取实付金额，不传 `coupon`。
  - 转账/还款带手续费时：`money` 必须**包含** `fee`；当存在 `fee` 时自动省略 `coupon`（钱迹官方会忽略 `coupon`）。
- **字段约束**：
  - 转账（`type=2`）与信用卡还款（`type=3`）不传 `catename`，且必须提供 `accountname` 与 `accountname2`。
  - `bookname` / `accountname` / `accountname2` / `tags` 均要求在钱迹中精确存在（否则整笔记账被拒）；AI 自动识别默认不带 `tags`，分类与账户清单仅在精确匹配或唯一无歧义包含匹配时替换。
  - `catename` 一二级之间使用 `/::/` 分隔，仅对 `catename` 与 `time` 保留 `/` 与 `:` 不编码，空格编码为 `%20`。

---

## 技术栈

| 类别 | 选型 |
|---|---|
| 语言与编译 | Kotlin `2.5.0` · JDK `21` · AGP `9.5.3` |
| UI 与导航 | Jetpack Compose（BOM `2026.12.00`）· Miuix `0.9.5-rc07`（`ui` / `preference` / `icons-symbol` / `glass` / `nav`） |
| 网络与序列化 | OkHttp `5.5.1` · kotlinx-serialization-json `1.13.0` · Kotlin Coroutines `1.11.0` |
| 存储与图片 | DataStore Preferences `1.3.0` · `files/history.json`（上限 200 条，临时文件 + `fsync` + `renameTo` 原子写入）· Coil 3 `3.7.0`（含 SVG） |
| SDK 版本 | `minSdk 26` · `targetSdk 36` · `compileSdk 37.2` |

> 说明：`miuix-blur` 声明 `minSdk 33`，应用在 `AndroidManifest.xml` 中通过 `tools:overrideLibrary` 覆盖以保持 `minSdk 26` 兼容，运行时依赖组件内置回退。

---

## 目录结构

```text
app/src/main/java/com/mc0xy/qianjibridge/
├── MainActivity.kt               # 主入口、权限申请、前台两跳发送 deeplink、3 秒限频与状态回写
├── ShareReceiveActivity.kt       # 接收系统图片分享、即时通知、拷缓存、启动后台服务
├── recognize/
│   └── RecognitionService.kt     # shortService 后台识别服务、Live Update 进度通知与缓存清理
├── ai/
│   └── AiClient.kt               # OpenAI 兼容请求、提示词拼装、响应解析、视觉探针与清单匹配
├── qianji/
│   ├── Bill.kt                   # 账单模型与分类分隔符 /::/ ↔ · 互转
│   └── DeeplinkBuilder.kt        # 钱迹参数校验、URL 编码与 deeplink 构建/唤起
├── data/
│   ├── SettingsStore.kt          # DataStore 偏好设置
│   ├── HistoryStore.kt           # history.json 并发安全原子读写（Mutex + tmp/fsync/rename）
│   └── ModelsDevRepository.kt    # models.dev 三层缓存、视觉能力批量判定、lobehub 图标映射
├── util/
│   └── ImageUtils.kt             # URI 拷缓存、1024px 缩略图、MIME 探测、原图 Base64 / 面积压缩
└── ui/
    ├── AppRoot.kt                # miuix-nav 路由、NavTransitions.expansion、HorizontalPager 弹簧切页
    ├── theme/AppTheme.kt         # MiuixTheme（跟随系统深浅色）与语义色
    ├── components/Common.kt      # SectionTitle、ChevronBackward 返回按钮、彩色图标、玻璃弹窗组件
    └── pages/
        ├── HistoryPage.kt        # 概览卡片、按日分组列表、状态胶囊、滚动条与阻尼回弹
        ├── EditBillPage.kt       # Hero 卡片、TabRowWithContour、分组分类选择器、AI 详情、GlassFAB
        ├── SettingsPage.kt       # 5 分组设置、待配置提醒、诊断徽标、默认资产快捷选择
        ├── MappingEditorPage.kt  # 管理分类（分组卡片+FlowRow）与管理账户（平铺列表+撤销删除）
        └── PickerSheets.kt       # 服务商与模型 GlassBottomSheet（视觉能力标注/排序/禁用）
```

---

## 构建与调试

### 环境要求
- JDK 21
- Android SDK（`compileSdk 37.2`）

### 常用命令

```powershell
# 构建 Debug APK
.\gradlew.bat :app:assembleDebug

# 运行单元测试（Deeplink 构建/校验/分隔符往返、视觉请求体与参数互斥）
.\gradlew.bat :app:testDebugUnitTest

# 通过 ADB 直接安装并启动（USB 或无线调试配对连接后）
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.mc0xy.qianjibridge/.MainActivity
```

> **无线调试小提示**：手机开启 VPN/TUN 代理时，「无线调试」弹窗可能显示虚拟 IP（如 `198.18.0.1`）；请使用 `设置 → WLAN` 中的真实局域网 IP 进行 `adb pair` 和 `adb connect`。

---

## 版本

当前版本：`2.0.0`（`versionCode = 2`）
