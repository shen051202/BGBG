# 包裹包裹 · 源码目录

这里存放「包裹包裹」（`mo.bgbg`，当前版本 `0.6.0-beta.4`）的原生 Android Java 源码、资源、页面脚本与单元测试。完整功能说明与构建方式请看根目录的 [README.md](../README.md)。

## 目录结构

- `AndroidManifest.xml`：应用清单、权限声明与组件配置（minSdk 26 / targetSdk 36）。
- `src/mo/bgbg/`：
  - `MainActivity.java`：三页联动首页、详情弹窗、设置、历史短信导入预览与主题切换。
  - `UI.java` / `Palette.java`：通用控件样式与四套浅色/深色主题配色。
  - `CainiaoActivity.java` / `WebSync.java` / `CainiaoJob.java` / `Cainiao.java`：菜鸟网页同步、分页加载、在途轨迹查询、定时任务与官方身份码模式。
  - `Parser.java` / `Shipment.java` / `Trace.java` / `Book.java`：取件码与单号解析、跨来源去重合并、同取件点归类、已取时间分组搜索与本地存储。
  - `ParcelListener.java` / `SmsImport.java` / `ParcelWidget.java`：通知监听、历史短信扫描与桌面小组件。
  - `Pull.java` / `PullFrame.java`：首页下拉刷新手势。
  - `UpdateCheck.java` / `Updater.java`：GitHub Releases 版本对比与自动/手动检查更新。
- `assets/`：菜鸟页面待收列表、已收列表、轨迹详情、滚动修复与分页脚本（仅在指定官方页面运行）。
- `res/`：图标、主题、动画与小组件布局。
- `tests/`：纯 Java 单元测试（`ParserTest.java`、`CainiaoTest.java`、`TransitTest.java`）与离线 Playwright 页面测试（`web-list.cjs`）。
- `build.ps1`：无 Gradle 的本地编译、测试、打包与签名脚本。

## 构建说明

在仓库根目录运行 `.\app\build.ps1` 即可完成测试与签名打包。请勿删除或外传 `.build/private/` 中的签名材料。
