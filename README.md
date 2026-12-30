# Star Reader (Clean Edition)

面向手机与平板的独立墨水屏阅读器，纯线条文字 UI、零动画、黑白高对比。
本分支为**从零建立的全新工程**（包名 `com.starreader.app`），不依赖 MD3 基座、UI 子模块与任何重型运行时。

## 保留能力

- 书架：列表 / 网格 / 紧凑三种布局，平板双栏自适应；书籍备注、已读/未读智能伴生分组
- 阅读器：TXT / EPUB、章节目录、净化替换规则、字号与行距、书签、手柄与翻页器按键
- 书源订阅与发现：兼容阅读（Legado）书源 JSON 结构与订阅 URL，支持搜索与发现页
- 阅读记录：时间轴事件与章节维度统计
- 漫画：图片页阅读、双页、高对比
- 有声书：系统 TTS 朗读、语速与播放控制
- 四语：简体中文 / English / 日本語 / 한국어 + 跟随系统，91 条界面词条四语全覆盖
- 主题：纸白 / 反色两套，纯黑白线条描边

## 明确删减

RSS 订阅、AI 对话与设置、Web 服务与内置管理页、气泡识别与翻译、实验室开关、
Firebase 遥测、有声书多角色规则与歌词、Haze/Backdrop/Capsule 模糊与动态玻璃、
ONNX/ML Kit 本地推理、Cronet、Ktor Server、Glide 双图片栈、主题市场。

## 构建

GitHub Actions 在推送到 `clean` 分支时自动产出 Debug APK；也可本地执行 `./gradlew assembleDebug`（JDK 21）。

## 许可

GPL-3.0。详见 `LICENSE` 与 `NOTICE`。
