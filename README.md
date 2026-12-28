# 钱迹桥 qianji-bridge

接收系统图片分享，AI 识别账单信息，生成钱迹 deeplink 自动记账的 Android 应用。

## 工作流程

```
相册/微信/支付宝 截图 → 系统分享 → 钱迹桥
  → 压缩图片 → AI 视觉识别（OpenAI 兼容接口）
  → 分类映射 + 默认账本/资产 → 组装 deeplink
  → 唤起钱迹完成记账 → 结果写入本地历史
```

## 功能

- **分享即记账**：注册系统图片分享目标，识别失败自动落入手动编辑兜底
- **AI 识别**：支持任意 OpenAI 兼容接口（Base URL / API Key / 模型名均可配置）
- **服务商与模型选择**：数据实时拉取自 [models.dev](https://models.dev)，支持按「图片输入」过滤视觉模型，内置离线快照兜底
- **服务商图标**：使用 [lobehub icons](https://lobehub.com/zh/icons)
- **分类映射**：AI 建议分类名 → 钱迹真实分类名（支持 `一二级/::/二级`）
- **历史记录**：最近 200 条，失败/待确认的单子可重新编辑再发
- **手动记账**：不走 AI 直接编辑账单发钱迹

## 接入说明

钱迹侧使用官方自动化记账接口（`qianji://publicapi/addbill`），
详见 https://docs.qianjiapp.com/plugin/auto_tasker.html
- 需要钱迹已登录；3 秒内限一次自动记账
- `catename` 匹配不到时钱迹会落到「其它」分类，所以推荐在设置里配置映射

## 技术栈

Kotlin · Jetpack Compose · Miuix 0.9.5-rc06 · OkHttp · DataStore · Coil3(SVG) · kotlinx-serialization

## 构建

```bash
./gradlew :app:assembleDebug     # 构建 APK
./gradlew :app:testDebugUnitTest # 单元测试
```

要求：JDK 21、Android SDK（compileSdk 37.2）
