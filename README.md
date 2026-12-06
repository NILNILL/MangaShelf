# 漫画架 MangaShelf

一个本地优先的安卓漫画 / 小说阅读器，提供**完全离线版**和**联网更新版**两种构建。

> 把漫画图片、PDF、EPUB/TXT 小说放进手机任意文件夹，在应用里选中该目录即可书架化管理与阅读。书库数据全部留在本地；离线版没有任何网络请求，联网版只访问本项目的 GitHub Releases 检查更新。

## 简介

漫画架是一款面向本地收藏的 Android 阅读器。它不提供在线书源，而是直接读取你自己整理的文件夹：图片按自然顺序成页，PDF 一个文件算一话，EPUB/TXT 一个文件算一章；压缩包可以在应用内解压到当前目录，解压结果会自动加上 `.nomedia`，不会被系统相册收录。多文件夹管理、扫描缓存、阅读进度、封面、主题色与夜间阅读都在本地完成。联网更新版只会访问本项目的 GitHub Releases，用来提示新版本，不收集任何用户数据。

### 两个构建版本

| 版本 | 网络权限 | 更新检测 | 适用场景 |
|---|---|---|---|
| `offline` | 无 | 无 | 完全离线使用，最干净 |
| `online` | 仅 `INTERNET` | 启动时 + 设置内手动检查 GitHub Releases | 希望自动收到新版本提示 |

两个版本功能完全一致，只是更新检测不同，包名相同，任选其一安装即可。

**下载**：[1.3.2 离线版](release/MangaShelf-v1.3.2-offline.apk) · [1.3.2 联网版](release/MangaShelf-v1.3.2-online.apk)

测试更新流程可装 [1.3.1 联网版](release/MangaShelf-v1.3.1-online.apk)（覆盖安装后能检测到 1.3.2）。

## 功能

### 书库

- 可添加多个漫画文件夹（SAF 授权），随时切换、添加、移除
- 记住上次浏览位置，进出目录、读完返回都保持滚动位置
- 子文件夹按自然顺序排序（`2` 在 `10` 前，`001/002` 稳定）
- 扫描结果缓存在本地，只有手动刷新才重新读取，打开更快
- 文件夹封面：优先 `icon.*`（兼容 `cover.*` / `封面.*` / `folder.*` / `poster.*`），否则用第一张图；封面不计入页数
- 卡片右上角标注内容类型：**漫画** / **小说**
- 全部章节：按文件夹分组，每组标题是文件夹名，下面 **两列卡片**依次排列；卡片只保留缩略图、名称与类型，右下角小按钮（或长按）可展开显示完整名称
- 小说文件夹没有封面时只显示名称与类型，不占缩略图位置

### 漫画

- 图片格式：`jpg` / `jpeg` / `png` / `webp`
- PDF：一个文件夹为一本书，**每个 PDF 一话**，按页渲染成图片阅读
- 压缩包：`zip` / `cbz` / `rar` / `cbr` / `7z`，勾选后解压到当前文件夹，带进度、可取消
- 解压目录自动写入 `.nomedia`，避免进入手机相册
- 书籍二级页面：封面、目录、开始 / 继续阅读、可展开的章节列表、子文件夹（特典、单行本）

### 小说

- 格式：`epub` / `txt`
- 一个文件夹为一本书，**每个文件一章**
- EPUB 图文混排：按 spine 顺序解析 XHTML，保留段落、标题与插图，插图缓存后显示
- TXT 自动识别 UTF-8 / UTF-16 / GBK(GB18030)
- 字号调节、目录、上一章 / 下一章
- 全局背景主题：米白 / 护眼绿 / 羊皮纸 / 夜间
- 阅读位置按内容块记录，换字号、刷新、重启后仍能继续

### 阅读器

- 条漫（竖向连续）与翻页（左右翻页）两种模式，切换时保持位置
- 单击屏幕显示 / 隐藏工具栏
- **双指缩放整体画幅**：缩放作用于整页 / 整条内容，而不是单张图片；最小为默认 1×，最大 6×，翻页模式可拖动查看，条漫模式放大后仍可上下滚动
- 图片按 1.5 倍屏宽解码 + 高质量过滤渲染，放大或缩小显示时保持清晰
- 夜间调暗三档；底部进度条、上一章 / 下一章、目录跳转
- 每章自动记忆页码

### 界面

- 右下角悬浮球：展开「全部章节 / 排序方式 / 设置」
- 设置页：全局主题色（深色 / 米白 / 护眼绿 / 羊皮纸）、相册隐藏开关、关于
- 联网版设置内提供「检测更新」，可查看当前跳过的版本并恢复提示

### 更新检测（仅联网版）

- 启动时访问本项目的 GitHub Releases，若有更高版本则弹窗提示版本号、更新说明与下载入口；GitHub API 限流时自动改用发布页跳转检测
- 弹窗内可勾选**跳过这个版本**：勾选后该版本不再打扰，直到仓库发布更新的版本才会再次提示
- 未勾选直接关闭：下次启动仍会提示
- 设置 → 检测更新：手动检查，有更新时同样给出下载方式，无更新会提示已是最新版本

## 技术栈

| 分类 | 选型 |
|---|---|
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose（BOM 2024.10.01）+ Material 3 |
| 架构 | 单 Activity + ViewModel + StateFlow（MVVM，单向数据流） |
| 构建 | Gradle 8.9、AGP 8.7.3、JDK 17+、Kotlin DSL + Version Catalog |
| 最低版本 | Android 8.0（minSdk 26），targetSdk 35 |
| 图片加载 | Coil 2.7（内存缓存 + 磁盘缓存） |
| 持久化 | DataStore Preferences、文件缓存（JSON 索引） |
| 文件访问 | Storage Access Framework（`DocumentsContract`，不使用 `DocumentFile` 递归） |
| PDF | `android.graphics.pdf.PdfRenderer`，按页渲染为 JPEG 缓存 |
| 压缩包 | JDK `ZipInputStream`、Apache Commons Compress（7z）、junrar（RAR4） |
| EPUB | jsoup（XHTML → 内容块） |
| 测试 | JUnit4（20 个单元测试，覆盖排序、格式识别、进度定位） |

## 项目结构

```
MangaShelf/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/mangashelf/reader/
│       │   │   ├── MainActivity.kt           单 Activity，页面切换与文件夹选择
│       │   │   ├── MangaApp.kt               Application，图片/PDF/EPUB 缓存清理
│       │   │   ├── data/
│       │   │   │   ├── Models.kt             数据模型（RootFolder / Page / Chapter / NovelBlock …）
│       │   │   │   ├── SafSource.kt          SAF 读取
│       │   │   │   ├── SafWriter.kt          SAF 写入（解压、.nomedia）
│       │   │   │   ├── MangaRepository.kt    目录扫描、自然排序、章节展开
│       │   │   │   ├── ArchiveExtractor.kt   zip / rar / 7z 解压
│       │   │   │   ├── PdfPageRenderer.kt    PDF 页渲染缓存
│       │   │   │   ├── NovelLoader.kt        EPUB / TXT 解析为内容块
│       │   │   │   ├── LibraryCache.kt       扫描结果缓存
│       │   │   │   └── Prefs.kt              DataStore 设置与阅读进度
│       │   │   ├── ui/
│       │   │   │   ├── AppViewModel.kt       全部状态与业务动作
│       │   │   │   ├── library/              书库、书籍二级页面、全部章节
│       │   │   │   ├── reader/               漫画阅读器、小说阅读器
│       │   │   │   ├── settings/             设置页
│       │   │   │   ├── components/           共用章节目录弹层
│       │   │   │   └── theme/                主题配色
│       │   │   └── util/NaturalOrder.kt      自然排序
│       │   └── res/                          图标、主题、字符串
│       └── test/                             单元测试
├── docs/软件说明.md                            功能与版本说明
├── scripts/
│   ├── download_toolchain.py                 下载 Android SDK 组件与 Gradle
│   └── build.ps1                             命令行构建 + 复制产物
├── gradle/                                   Wrapper 与版本目录
├── release/                                  已签名的 APK
├── build.cmd                                 一键构建入口
├── build.gradle.kts / settings.gradle.kts / gradle.properties
├── keystore.properties.example               签名配置示例
├── CHANGELOG.md
└── README.md
```

## 构建

### 方式一：Android Studio

1. 用 Android Studio 打开项目根目录。
2. 等待 Gradle Sync 完成（首次会下载依赖）。
3. 选择 `app` 运行到设备。

### 方式二：命令行（无需 Android Studio）

```bat
:: 1) 下载 Android SDK 组件与 Gradle（约 250MB）
python scripts\download_toolchain.py

:: 2) 确认 local.properties 中的 sdk.dir 指向 .toolchain\android-sdk
::    例：sdk.dir=E:/path/to/MangaShelf/.toolchain/android-sdk

:: 3) 构建
build.cmd
```

产物位于 `app/build/outputs/apk/<edition>/release/`，脚本会复制两个版本到 `dist/`：

```
dist/MangaShelf-v1.3.2-offline.apk
dist/MangaShelf-v1.3.2-online.apk
```

也可以单独构建：

```powershell
gradlew.bat assembleOfflineRelease
gradlew.bat assembleOnlineRelease
```

### 签名

- 未提供 `keystore.properties` 时，release 使用 debug 签名，可直接安装。
- 需要固定签名时，复制 `keystore.properties.example` 为 `keystore.properties` 并填写自己的 keystore。
- 已签名的成品放在 `release/` 目录。

### 测试

```powershell
gradlew.bat testOfflineReleaseUnitTest
```

## 权限与隐私

- **离线版**：不申请 `INTERNET` 权限，应用没有任何网络行为。
- **联网版**：仅申请 `INTERNET`，只请求本项目的 GitHub Releases API 与下载页，不采集、不上传任何数据。
- 两个版本都不申请存储权限，所有文件通过系统「选择文件夹」（SAF）授权访问。
- 阅读进度、主题、文件夹列表等只保存在应用私有目录。
- 解压 / 自动隐藏相册功能需要目标文件夹的写入权限；没有权限时会跳过，不影响阅读。

## 已知限制

- RAR5 压缩包不支持解压（junrar 仅支持 RAR4），会给出明确提示。
- 加密压缩包、带 DRM 的 EPUB 无法打开。
- 目录内容变化不会自动感知，需要在书库手动刷新。
- 「全部章节」扫描上限：10 层目录、3000 个条目。
- 解压只保留图片文件，其他格式会被跳过。

## 版本

当前版本 1.3.2（联网版），更新记录见 [CHANGELOG.md](CHANGELOG.md)，详细说明见 [docs/软件说明.md](docs/软件说明.md)。

## 开发者

NIL

## 许可

本项目采用 [MIT License](LICENSE) 开源。
