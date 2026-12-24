# 包裹包裹 (BGBG)

轻量、无广告、零第三方依赖的原生 Android 快递清单。

- 当前版本为 `0.6.0-beta.5`
- 包名：`mo.bgbg`
- 系统要求：Android 8.0（API 26）及以上
- 安装包体积：约 100 KB（纯原生 Java + Android SDK，无 Gradle 与第三方运行时依赖）

## 下载安装

- [前往 Releases 下载最新安装包](https://github.com/shen051202/BGBG/releases/latest)（下载 `BGBG-*.apk`，支持 Android 8.0 及以上）。
- 安装后可通过 GitHub Releases 自动或手动检查新版本。使用同一签名的 `mo.bgbg` 版本可以直接覆盖更新。

**还在用 `mo.shunlu` 的用户请先保留旧版。** 新旧版的[应用 ID](https://developer.android.com/build/configure-app-module) 不同，可分别安装。新版不会自动迁移旧版的包裹、取件码和备注。请先在新版核对需要保留的记录，再决定是否卸载旧版。[卸载会清除旧版保存在本机的应用数据](https://developer.android.com/training/data-storage)。

## 0.6.0-beta.5 修复

- 运单尾号冲突时分开保留，已取包裹不会只凭尾号匹配新的取件码。手动合并前可再次核对两条记录。
- 区分「等待取件通知」与实际入柜消息。楼栋、单元明确不同的取件点分开展示，同一地点相邻柜号仍可归组。
- 菜鸟只返回部分轨迹时保留历史站点。首页显示列表同步时间，单件轨迹查询失败可在卡片上重试。
- 检查版本时收到 HTTP 404 会提示暂时无法获取版本信息，保留上次成功检查的结果。

## 主要功能

- **三页联动清单**：「待取 / 在途 / 已取」支持顶部分段条拖动与页面正文左右滑动切换。
- **菜鸟网页版同步**：通过 `page.cainiao.com` 官方「我的快递」入口，导入待收列表、在途物流时间线和历史已收包裹（支持分页加载更多），支持首页下拉刷新和可选的定时后台同步。
- **内置菜鸟身份码**：右下角悬浮胶囊与菜鸟驿站卡片右上角均提供一键入口，复用本机网页登录态，自动调高屏幕亮度、点击条码放大，并提供跳转原生菜鸟或淘宝 App 兜底。
- **多来源导入**：支持导入近 30 / 90 天历史短信、监听通知栏快递消息（菜鸟、淘宝、京东、拼多多、短信）、系统文字分享以及手动添加。
- **智能去重与归类**　按完整运单号、4 位尾号和站点信息匹配包裹，也可在详情页核对后手动合并。待取件按取件点分组，在途件按「派送中 → 运输中 → 待揽收」排序。
- **已取归档与搜索**：按「最近 7 天 / 月份 / 年份+月份」分组展示，记录满 8 条自动显示搜索框，支持按商品名、取件点、取件码和运单号检索。
- **外观与小组件**：内置藤紫、青瓷、暖米、雾灰四套浅色/深色主题，桌面小组件随主题联动并支持自定义透明度、字号和是否隐藏取件码；设置内提供可选「防止截屏」隐私开关与 GitHub Releases 自动/手动检查更新。

## 隐私与权限

- 无自建服务端、无广告、无数据统计 SDK。
- 本地数据存放在应用私有目录，`allowBackup="false"`。
- 菜鸟同步与身份码仅在指定的 `page.cainiao.com` 页面与淘宝官方登录页内运行，应用本身不读取或导出密码、验证码及 Cookie。
- 通知使用权与短信读取权限均为可选；导入时只在本地提取取件码、站点、运单号等字段，不保存通知或短信原文。

## 源码构建与测试

本项目不使用 Gradle，直接通过 PowerShell 与本地 JDK / Android SDK 构建。

环境要求：

- JDK 17
- Android SDK Platform 36（`android.jar`）
- Android Build Tools 36.0.0

在仓库根目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\app\build.ps1
```

构建脚本会先运行 `ParserTest`、`CainiaoTest`、`TransitTest`、`UpdateTest` 和 `PickupReviewTest` 五组 Java 检查，再通过 `aapt2`、`javac`、`D8`、`zipalign`、`apksigner` 编译打包并校验 APK，输出至 `dist/`。

如构建工具不在默认 `.build/` 目录，可通过环境变量指定：

- `BGBG_JDK`：JDK 目录
- `BGBG_ANDROID_JAR`：`android.jar` 文件路径
- `BGBG_TOOLS`：Build Tools 目录

离线网页脚本测试（需要 Node.js、Playwright 和 Edge）：

```powershell
node .\app\tests\web-list.cjs
```

> 首次构建会自动在 `.build/private/` 下生成本机签名密钥。**请妥善保留该目录且不要提交到代码仓库**，否则后续重新生成的密钥将无法覆盖安装手机上的旧版本。

## 致谢与协议

- 本项目源码采用 [MIT License](LICENSE)。
- 取件码匹配规则部分改编自 [ExpressAssistant v0.7.3](https://github.com/Halo0sama/ExpressAssistant/tree/v0.7.3) 的 `GoodsPresentation.kt`，其 MIT 声明见 [app/LICENSE-ExpressAssistant.txt](app/LICENSE-ExpressAssistant.txt)。
