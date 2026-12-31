# Star Reader

面向手机与平板的**独立墨水屏阅读器**。纯线条文字 UI、零动画、黑白高对比，从零构建，不继承任何旧工程代码。

> 本分支（`clean`）是全新独立工程，包名 `com.starreader.app`。仓库的 `main` 分支为基于 `legado-with-MD3` 改造的首版，两者**不共享代码、不共享构建链**，互不影响。

---

## 设计原则

墨水屏设备的瓶颈通常不在「画多少像素」，而在「触发多少次整屏刷新」与「低功耗 SoC 上的 Compose 重组开销」。因此本工程采用以下硬约束：

- 纯黑白配色，仅「纸白 / 反色」两套主题；无灰阶渐变、无模糊、无玻璃态
- 1dp 实线描边，零圆角、零阴影、零动画、无点击波纹
- 静态列表与懒加载，避免动态封面、滚动特效与预测性返回动画
- 单一图片栈（Coil 3），不混用双栈；无本地 AI 推理、无后台常驻服务

---

## 已实现功能

| 模块 | 能力 |
|---|---|
| 书架 | 列表 / 网格 / 紧凑三种布局，平板双栏自适应；书籍备注；智能伴生分组（全部 / 未读 / 已读） |
| 阅读器 | TXT 与 EPUB 解析分章、目录跳转、进度保存、书签、字号与行距调节、净化替换规则（正则，每章显示前生效）；使用 Compose `TextMeasurer` 按真实字形与容器像素实测分页，段距不足时省略段距而非推走整行，自适应版心/页边距/段距使每页精确铺满，平板宽屏自动双页铺满（可切单页/双页/自动）；在线章节磁盘缓存 + 后台预加载（可配置前 1 章与后 0/1/3/5 章），净化规则变更自动失效，支持一键清理缓存 |
| 应用内更新 | 「我的 → 检查更新」读取 GitHub Releases `latest` 通道，显示版本与更新说明、下载进度条，调用系统安装器覆盖升级；首次使用需授权「安装未知来源应用」 |
| 书源与发现 | 导入阅读（Legado）书源 JSON 与订阅链接（大批量导入显示进度提示）、启用/停用/批量管理/连通性测试；发现页书源折叠条与分类折叠条（选中后自动收起）、每排 5 本的封面网格列表、已启用书源内搜索；支持 CSS 选择器、JSONPath 与 Rhino JS 规则（`@js:` / `<js>`、`java.ajax` / `md5Encode` / `put` / `get` 等） |
| 阅读记录 | 时间轴事件流 + 章节维度统计，展示今日与累计数据 |
| 漫画 | 图片页阅读、双页模式、高对比（二值化）模式 |
| 有声书 | 调用系统 TTS 朗读，支持播放/暂停/停止与语速调节 |
| 翻页控制 | 触屏翻页，以及手柄与翻页器按键映射（DPAD、PAGE_UP/DOWN、音量键、L1/R1、BUTTON_1–4） |
| 界面语言 | 简体中文 / English / 日本語 / 한국어 + 跟随系统；198 条界面词条四语 100% 对齐 |
| 主题 | 纸白 / 反色两套，纯黑白线条 |

---

## 明确不包含

按精简目标移除，且**不从旧工程引入对应依赖**：

- RSS 订阅、AI 对话与 AI 设置、内置 Web 服务与管理页
- 漫画气泡识别与翻译配置、实验室实验性开关
- Firebase Analytics / Performance 与一切遥测上报
- 有声书多角色规则与歌词视图
- Haze 模糊 / Backdrop / Capsule / 动态玻璃与主题市场
- ONNX / ML Kit 本地推理、Cronet、Ktor Server、Glide + Coil 双图片栈、Room

---

## 技术栈与构建基线

- Kotlin 2.4.21 + Jetpack Compose（Compose BOM 2026.09.00 / Material3 1.5.0-beta01）
- Android Gradle Plugin 9.5.3，JDK 21，compileSdk 37.2 / minSdk 26 / targetSdk 37
- 运行时依赖仅：OkHttp 5.5.0、Jsoup 1.16.2、Coil 3.6.3、Kotlinx Serialization / Coroutines、Rhino 1.7.15（书源 JS 引擎）
- 权限仅声明 `INTERNET`、`ACCESS_NETWORK_STATE` 与 `REQUEST_INSTALL_PACKAGES`（应用内更新）

**当前基线**（云编译实测）：Debug APK 约 13.6 MB / 76 个包内条目，从零构建约 2 分 15 秒。

### 云编译

推送到 `clean` 分支自动触发 `.github/workflows/build-star-reader.yml`，也可在 Actions 页面手动运行 `Build Star Reader Clean APK`。构建完成后在对应 run 的 Artifacts 下载 `StarReader-Clean-APK-<编号>`，同时自动发布到 GitHub Releases 的 `latest` 通道供应用内更新读取。

### 本地构建

需要 JDK 21 与 Android SDK platform 37.2：

```bash
./gradlew assembleDebug
```

产物位于 `app/build/outputs/apk/debug/`。debug 与 release 共享固定签名 `app/signing/debug.keystore` 与包名 `com.starreader.app`（无 `.debug` 后缀），本地构建与云编译签名一致，可直接覆盖安装。该 keystore 仅用于分发一致性与侧载测试，不提供密钥保密性。若从 2.3.4 及更早的 `.debug` 包升级，需先卸载旧包一次；此后可直接应用内一键更新。

---

## 兼容性与已知边界

1. **书源**：对齐 Legado 的发现与搜索规则链路——支持 CSS 选择器、JSONPath、`@js:` / `<js>` 规则与 `jsLib` 共享脚本库；支持 `@js:` 动态生成的发现分类、静态 `名称::地址` 与 JSON 分类数组、`header` 动态请求头、相对地址基于书源域名解析、`ruleBookInfo.init` 下钻、`java.ajax` / `md5Encode` / `put` / `get` / `getVariable` 等桥接，并按域名维护 Cookie。仍不支持需要 WebView 登录、持久化 `java.getCookie` 或自定义复杂 Java 类的书源；具体站点能否返回数据取决于上游接口是否放行。
2. **本地格式**：首版支持 TXT 与 EPUB；PDF、MOBI、AZW3 尚未纳入。
3. **数据持久化**：书籍、书源、替换规则、阅读记录与设置以本地 JSON 文件保存，不含云端同步。
4. **面板控制**：通用 Android APK 不直接下发 EPD 面板波形与局部刷新指令；墨水屏优化集中在软件侧（零动画、静态渲染、减少无效重绘）。如需厂商级局部刷新与灰度波形，需针对具体机型接入厂商 EPD SDK。

---

## 目录结构

```
app/src/main/java/com/starreader/app/
├── MainActivity.kt          # 入口与硬件按键分发
├── model/Models.kt          # 书籍、书源、规则、阅读记录与设置模型
├── data/Store.kt            # 本地 JSON 持久化与状态
├── core/
│   ├── BookParser.kt        # TXT / EPUB 解析与分章
│   ├── TextCleaner.kt       # 净化替换规则
│   └── SourceEngine.kt      # 书源订阅与发现规则引擎
└── ui/                      # 线条文字墨水屏 Compose 界面
```

---

## 许可与致谢

Star Reader 以 **GPL-3.0** 发布，详见 `LICENSE` 与 `NOTICE`。

本工程为独立从零实现，不包含 Legado、`legado-with-MD3` 或 `crosspoint-reader` 的源代码。书源 JSON 结构与发现规则遵循 Legado 开放生态约定以实现互操作；墨水屏刷新节奏与排版原则参考了 `crosspoint-reader`（MIT License）的设计文档。
