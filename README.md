# 词块 WordChunk

一个纯离线的安卓英语学习应用，包含两个并列模块：**词块**（背单词、听写、复习，内置人教版初中英语词库）与**新概念英语学习**（分册课程、单词表、逐句中英点读、课后练习）。英语发音使用内置 Piper lessac-low 美音模型，经 sherpa-onnx 在设备本地合成，整页尽量一屏显示。

- 当前版本：**v0.9.1**（versionCode 17）
- 技术栈：Kotlin + Jetpack Compose + Room + DataStore + sherpa-onnx（离线神经语音）+ 系统 TTS 回退
- 权限：**不申请任何系统敏感权限**（无 INTERNET，无存储权限；文件读取走系统文件选择器）。APK 里唯一一条 `uses-permission` 是 androidx 自动生成的 `com.wordchunk.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` 内部签名权限，不涉及用户数据
- 最低版本：Android 8.0（API 26），编译 SDK 36
- 构建产物：`assembleDebug` 产出约 65MB 的 debug APK（含约 19MB 离线语音模型资产与约 0.8MB 新概念课程数据）；`testDebugUnitTest` 的 73 个单测全部通过

## 下载安装

到 GitHub 仓库的 **Releases** 页面下载最新安装包：

- `https://github.com/maxco1919/wordchunk/releases`

Release 附件由 GitHub Actions 在推送 `v*` 标签时自动构建并上传，文件名为 `wordchunk-vX.Y.Z-debug.apk`；也可以从 Actions 的构建产物中下载。

## 功能

| 模块 | 说明 |
| --- | --- |
| 首页 | 顶部「词块 / 新概念英语」模块切换与词块首页并列；「今日任务」进度环、当前词书选择、三档学习统计卡；**背单词 / 听写测试 / 复习**三个入口为三行上下排列的等宽卡片（图标 + 标题 + 副标题 + 右箭头），另有学习统计与设置入口 |
| 新概念英语学习 | 与词块并列的独立模块：分册课程（一至四册 276 个单元）→ 单元内「单词表 / 课文 / 练习」三栏；单词表点击朗读；课文逐句中英对照、点击任意句子点读、可切换显示中文与慢速 0.6x，提供「播放 / 暂停」顺序播放整课（英语走内置 Piper lessac-low 美音模型，按音频时长逐句衔接），播放时页面随朗读缓慢自动上滑；练习按本课单词与课文生成「看英文选中文 / 看中文选英文 / 课文填空」四选一题，完成后记录最高分与单元进度；首页提供「继续学习」。英语语音使用内置 Piper lessac-low 美音模型（sherpa-onnx 离线合成） |
| 词库导入与管理 | CSV / TXT 导入，自动识别 UTF-8 与 GBK、自动探测分隔符与表头、列映射预览、重复词跳过或覆盖；支持「单元」列，可多词库并存、搜索；**删除词书入口只放在词书详情页**（紧跟在「设为当前词书」之后，二次确认后删除），词库列表和单词行不再出现删除按钮，避免误删 |
| 内置人教版词库 | 人教版初中英语五册（七上/七下/八上/八下/九年级）按教材单元切分，共 2263 词，其中 2229 词带英中对照例句，一键导入 |
| 背单词（合并页） | 单元 chips 横向滚动 + 进度 + 「只看待学」；单词出现即按「一元一辅切」切成 `re·mem·ber`，字号按词长自适应，点音节块放慢朗读整词并高亮该音节；**单词卡和例句卡各带「朗读 / 慢速」按钮**，慢速为当前语速的 0.6 倍；切词自动发音（可在设置关闭）；例句大字号展示、可朗读/换句并高亮目标词片段；**单词卡 → 中文释义 → 例句 → 三档反馈**按剩余高度分配卡片，去掉纵向滚动；「上一个 / 下一个」放在单词卡底部左右；三档反馈「不认识 / 模糊 / 认识」（模糊不清零连续次数，6 小时到 1 天内回访） |
| 发音引擎 | 英语单词与例句优先使用内置 Piper `lessac-low` 美声模型，经 sherpa-onnx 在设备本地合成，不需要系统英语语音包；内置模型未就绪、加载失败或合成失败时自动回退系统 TTS。中文题干、系统回退语音与口音设置走系统 TTS；设置页展示神经引擎状态、当前系统引擎与失败原因，并提供语速（0.6x–1.4x）、切词自动发音、美音/英音与重新检测入口 |
| 学习计划与统计 | 首页「今日任务」显示今日新学进度、今日已学次数与连续打卡天数；「学习统计」页展示连续打卡、累计学习次数、正确率、近 7 天学习柱状图，以及当前词书「未学 / 学习中 / 已掌握」分布（连续 3 次点「认识」记为已掌握）；设置页可调每日学习目标 10 / 20 / 30 / 40 词 |
| 辅助记忆 | 难词星标、认识/模糊/不认识三档评分、错词自动归集、待复习/错词/难词三档列表，任选一档可重复练习 |
| 听写测试 | 默认朗读中文释义、看中文写英文；题目旁「英文读音」按钮点一次播一次；每个字母一个下划线空格且居中；底部「上一个 / 下一个」循环切题并恢复该题作答；可慢速重听、忽略大小写判定、逐字差异反馈、错词清单与一键重练；范围可选整册 / 指定单元 / 错词 / 难词 |
| 外观 | 全局护眼浅豆绿背景；全面屏适配（edge-to-edge + `safeDrawing` 边距，顶栏不再与状态栏重叠）；统一圆形返回按钮、卡片描边与圆角；自适应圆角应用图标（书页 + 音节块 + 发音波形） |

> 听写题干的中文朗读依赖设备已安装中文 TTS 语音包；缺失时题干文字仍会显示在屏幕上，可直接看文字作答。内置例句来自公开开源词库，来源与许可见 [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)。
>
> 离线神经语音首次启动会把约 19MB 的模型资产从 APK 复制到应用私有目录（`noBackupFilesDir/tts`），校验完整后以绝对路径加载，因为 espeak-ng 的音素数据需要真实文件路径。应用会扫描系统默认引擎与其它已安装 TTS 引擎，缺语音包时设置页和背单词页会提示并给出「系统语音设置 / 安装语音数据 / 重新检测」入口。Android 11+ 已在 Manifest 的 `<queries>` 中声明 `android.intent.action.TTS_SERVICE`。模型与引擎许可见 [docs/THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md)。

## 构建

需要 JDK 17 与 Android SDK（`platforms;android-36`、`build-tools;36.0.0`）。

```bash
gradle assembleDebug        # 产出 app/build/outputs/apk/debug/app-debug.apk
gradle testDebugUnitTest    # 跑核心算法、词库与新概念模块单测（73 个）
```

版本矩阵固定在 `gradle/libs.versions.toml`：AGP 8.13.2 / Kotlin 2.2.21 / KSP 2.2.21-2.0.5 / Compose BOM 2025.09.00 / Room 2.8.5 / Gradle 8.14.3。离线语音依赖仓库内的本地 AAR `libs/sherpa-onnx-static-link-onnxruntime-1.13.8.aar`，模型资产位于 `app/src/main/assets/tts/`。

> 注意：Compose BOM 2025.12 与 navigation-compose 2.10.x 的 AAR 元数据要求 **AGP 9.1+ 和 compileSdk 37**，与本项目当前的 AGP 8 线不兼容。升级这三个版本时必须同步升级 AGP 与 compileSdk，否则会在 `checkDebugAarMetadata` 阶段失败。

`settings.gradle.kts` 在本地开发机默认把阿里云 Maven 镜像放在官方仓库之前：直连 `dl.google.com` / `repo1.maven.org` 时偶发下载中断（表现为构建卡在 `kspDebugKotlin`，线程栈停在 TLS read）。在设置 `CI=true` 的环境（如 GitHub Actions）中会自动跳过国内镜像、改用官方仓库。

本仓库**不带 `gradle-wrapper.jar`**（开发机无 Gradle，无法生成该二进制）。`.github/workflows/android.yml` 用 `gradle/actions/setup-gradle` 直接调用 `gradle` 命令，不依赖 wrapper。若要用 Android Studio 打开：

1. 在 Actions 页手动触发一次 workflow，会额外产出 `gradle-wrapper` artifact，下载后提交回仓库；
2. 或任意装有 Gradle 的机器执行 `gradle wrapper --gradle-version 8.14.3`；
3. 或在 Android Studio 里设置 Gradle 为本地安装（Settings → Build Tools → Gradle → Use Gradle from: Local installation）。

### 发布新版本

推送 `v*` 标签会触发 `Android CI`：先跑单测并构建 debug APK，再由 `release` job 自动创建 GitHub Release 并上传 `wordchunk-<标签>-debug.apk`。

```bash
git tag v0.9.0
git push origin v0.9.0
```

## 工程结构

```
app/src/main/java/com/wordchunk/
├─ WordChunkApp.kt          Application + 手写依赖容器（AppContainer）
├─ MainActivity.kt          单 Activity 入口
├─ navigation/              路由表与 NavHost
├─ data/
│  ├─ db/{entity,dao}/      Room 四张表与查询
│  ├─ model/                查询投影（WordWithState / BookProgress）
│  └─ repo/                 词书、学习、导入、示例词库灌入
├─ core/
│  ├─ phonics/              一元一辅切切分算法与规则表
│  ├─ importer/             编码嗅探、分隔符探测、表头映射、解析校验
│  ├─ review/               复习调度（三档反馈）、学习统计计算与听写判定
│  ├─ nce/                  新概念课程模型、TSV 解析与练习生成
│  ├─ audio/                内置神经语音（sherpa-onnx）与系统 TTS 封装
│  └─ settings/             DataStore 设置
├─ assets/nce/              内置新概念课程数据（books.txt + nce1-4.txt）
└─ ui/
   ├─ theme/ components/    主题与复用组件
   └─ screen/               12 个界面（词块 9 个 + 新概念 3 个）
```

依赖方向是单向的：`ui → data → core`，`core` 不依赖 Android（除 `audio`/`settings`），因此切分、解析、调度、判定四个核心模块都能在 JVM 上单测。

## 文档

- [docs/wordbank-format.md](docs/wordbank-format.md)：词库文件规范与示例
- [docs/phonics-rules.md](docs/phonics-rules.md)：一元一辅切规则、实现细节与已知边界
- [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)：内置词库与例句来源
- [docs/THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md)：第三方模型与引擎许可

## 内置人教版词库

词库入口：**词库 → 导入人教版词库**（首次安装且词库为空时也会自动导入）。

| 册 | 词数 | 单元 |
| --- | --- | --- |
| 七年级上册 | 285 | Starter Unit 1–3 + Unit 1–7（共 10 个） |
| 七年级下册 | 447 | Unit 1–8 |
| 八年级上册 | 532 | Unit 1–8 |
| 八年级下册 | 549 | Unit 1–8 |
| 九年级 | 450 | Unit 1–8 |
| 合计 | 2263 | 42 个单元 |

对应 **2024 年新版人教版**（七年级带 Starter Unit）。如果你用的是 2012 版教材，单元划分与词数会不一致。

原始词表共 2284 条，其中 22 条没有收录：`as … as …`、`not only … but also …`、`too … to` 这类语法句型拿去做单词卡和听写没有意义，`3D`、`Voyager 1` 含数字也不符合词条规则。其余条目的括号占位说明（`(of sth)`、`(sb)`）被去掉，`a lot of / lots of` 这类变体拆成两条各自保留。

词表整理自开源项目 [cyforkk/pep-english-words](https://github.com/cyforkk/pep-english-words) 与 [wenchester8-droid/english-starry-sky](https://github.com/wenchester8-droid/english-starry-sky)，后者在数据文件里注明「课本词表与录音仅供本班学习」。**教材词表的版权归人民教育出版社**，本仓库内置这些数据仅用于个人学习，不做商业分发；如需分发请自行移除 `app/src/main/assets/renjiao/` 并让用户用自己的词表导入。

## 新概念英语词库（独立 CSV）

仓库 `wordbanks/nce/` 提供《新概念英语》1-4 册的导入文件，按课次分组，含词性、释义与音标，可直接从「词库 → 导入」选中导入：

| 文件 | 词条数 | 课次数 |
| --- | --- | --- |
| 新概念英语第一册.csv | 860 | 113 |
| 新概念英语第二册.csv | 839 | 96 |
| 新概念英语第三册.csv | 1040 | 60 |
| 新概念英语第四册.csv | 780 | 48 |
| 新概念英语1-4册合订.csv | 3335 | 316 |

数据整理自 [newconceptenglish.com 词汇大全](https://www.newconceptenglish.com/index.php?id=words)（97 版教材），转换规则与版权说明见 [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)。这些词库以文件形式提供，不内置在 APK 里；导入时每册按文件名生成独立词书。

## 新概念英语学习模块

应用首页顶部提供「词块 / 新概念英语」切换。新概念模块内置《新概念英语》1-4 册课程，学习流程参考两个公开站点：逐句点读 + 中英对照的组织方式参考 [nce.ichochy.com](https://nce.ichochy.com/)，分册课程 → 单词表 → 课文 → 练习的流程参考 [夸克英语笔记](https://www.ncego.com/)。

| 册 | 单元数 | 课文句子 | 单词 |
| --- | --- | --- | --- |
| 第一册（First Things First） | 72（两课一单元） | 1324 | 860 |
| 第二册（Practice and Progress） | 96 | 1429 | 839 |
| 第三册（Developing Skills） | 60 | 1611 | 1040 |
| 第四册（Fluency in English） | 48 | 1285 | 780 |
| 合计 | 276 | 5649 | 3519 |

- 课程数据存放在 `app/src/main/assets/nce/`，由 `tools/build_nce_lessons.py` 从 `tools/upstream/nce/` 的原始 LRC、目录与 `wordbanks/nce/` 词表离线生成；句子数据来自 MIT 许可的 [iChochy/NCE](https://github.com/iChochy/NCE) 点读系统（`nce.mleo.site`），单词音标释义来自 newconceptenglish.com，版权说明见 [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md)。
- 学习进度保存在独立的 DataStore（`nce_progress`），记录已完成单元、练习最高分与上次打开的单元；完成练习即视为完成该课。
- 英语朗读复用现有的 `TtsSpeaker`，优先走内置 Piper lessac-low 美音模型，不可用时回退系统 TTS。

## 已知边界

1. **拼读切分是字母层面的辅助工具**，不保证与音标逐音节对齐。多音节词里元音弱读成 /ə/ 这种情况，只看字母是看不出来的。
2. **分块发音依赖整词或音节合成**；内置神经语音只保留一个美声（lessac-low）音色，不区分英音/美音口音，切换系统口音只影响回退的系统 TTS。
3. **复习间隔是固定阶梯**（1/2/4/7/15/30 天），不是 SM-2/FSRS；「模糊」反馈不清零连续次数，间隔限制在 6 小时到 1 天之间。算法集中在 `ReviewScheduler`，替换实现即可升级。
4. **示例词库为自编释义**，仅用于跑通流程，不替代任何正式词表。
5. 导入目前支持 CSV / TXT；XLSX 需要引入 OOXML 解析，PDF 需要额外引擎，均留在 `WordBankParser` 之外，后续按接口扩展。
6. **中文题干朗读与神经语音回退仍依赖系统 TTS**。若设备上所有引擎都不支持英语（部分国行系统只内置中文引擎），内置神经模型可以正常承担英语朗读；但内置模型加载失败时仍需在系统「文字转语音」里启用支持英语的引擎，或安装带英语语音的引擎应用。
7. **新概念课程数据对应 97 版教材的公开整理版本**。第一册按两课合并为一个单元（72 个单元），第二至四册一课一单元；部分课文 LRC 保留了课前导读问题句。单词表来自另一份按课词表，不同版本教材的课次和词条可能有差异。教材原文、译文与词表版权归原权利人所有，内置数据仅供个人学习使用。

## License

MIT
