# 走一段 · 正式 Android 前端

基于本仓库已确认的 Compose 原型逐页融合真实记录能力。正式工作分支 `codex/integrate-live-frontend`，保留原型提交历史；未合并到默认分支前，以此分支作为融合进度来源。

## 实现边界

- 发现：直接复用原型卡片、横幅、场景、搜索等组件。默认本机模式不提供虚构公开路线；Debug 的“预览原型”切换示例视觉数据，并持续标明预览状态。
- 记录：真实 GPS/传感器采集、途中记录、暂停继续、结束保存、LIVE 地图和距离；不要求登录。
- 我的：原型布局接本机真实记录，统计从已完成路线计算，点击查看历史地图。未实现的编辑、删除、发布明确提示，不修改数据。
- LIVE：沿用已验证算法，不在前端迁移中调参。原始点和传感器数据保留；无运动信息的旧路线维持既有 GPS 回退。
- 后端、P4、Web 管理后台不在本阶段。

## 本地构建

JDK 21，Android SDK Platform 37，既有 Gradle wrapper。应用 ID 保持 `com.citywalk.app`，minSdk 26、targetSdk 35，Room v3。

在本机 `local.properties` 配置 sdk.dir 和 AMAP_KEY，或通过 AMAP_ANDROID_KEY 提供地图 Key。不要提交该文件和密钥。地图 SDK 需按许可自行取得与既有工程匹配的 JAR/SO，分别放入 app/libs 和 app/src/main/jniLibs；当前文件名版本见下方。干净克隆不会自动含有这些本机二进制资源。

`AMap3DMap_11.3.300_11.3.300.173_AMapSearch_9.8.1_AMapLocation_11.3.300_20261120.jar`

```powershell
python scripts/verify_live_baseline.py
.\gradlew.bat :app:assembleDebug :app:runCitywalkJvmTests
```

首次构建需联网取得依赖。不要更改签名后尝试卸载旧 App 来解决安装错误；应使用与既有安装一致的本机签名，安装前备份，使用 `adb install --no-streaming -r` 保留数据覆盖安装。

## 目录

- app/src/main/java/com/example：原型页面、组件与 UI 预览模型；仍保留原始包分界便于核对迁移。
- app/src/main/java/com/citywalk/app：真实采集、数据、LIVE、历史回放与 FrontendRoot 适配入口。
- docs/live-core-baseline.json：核心 SHA-256 清单；不是采样数据。
- contracts：规划中的接口文档，尚无后端服务。

原型的演示记录计时器不作为真实采集入口。当前入口为 MainActivity → FrontendRoot；记录标签只接真实 RecordScreen。示例内容不会导入本机记录。完整整理/照片编辑/参考路线生成属于后续功能。
