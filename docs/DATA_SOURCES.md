# 数据来源与许可

本项目的内置人教版词库与例句来自公开开源资料，仅用于个人非商业学习。

## 词表（unit / word / phonetic / meaning）

- 来源一：[cyforkk/pep-english-words](https://github.com/cyforkk/pep-english-words)
- 来源二：[wenchester8-droid/english-starry-sky](https://github.com/wenchester8-droid/english-starry-sky) 的 atlas 词表
- 教材单词表、音标与中文释义版权归人民教育出版社所有，经同意用于非营利教学，禁止商用。

## 例句（example 列）

- 来源：[wenchester8-droid/english-starry-sky](https://github.com/wenchester8-droid/english-starry-sky) 的 `scripts/examples{7a,7b,8a,8b,9}.json`
- 上游许可原文要点：
  - 项目自己制作的例句挑选与翻译：**CC BY-NC 4.0**（署名、非商业）
  - 来自词光 Word Atlas 的部分例句：**CC BY 4.0**，署名 **Word Atlas contributors**
- 本应用按上述许可保留署名，并限定为非商业个人学习用途；不分发音频、不用于商业用途。
- 原始下载文件保存在 `tools/upstream/`，由 `tools/build_examples.py` 离线转换为 CSV，可重复生成。

## 新概念英语 1-4 册词库（wordbanks/nce/）

- 来源：[newconceptenglish.com 词汇大全](https://www.newconceptenglish.com/index.php?id=words)，页面自述整理自 97 版教材，共 3610 个单词和短语、分布在 319 课中；实际解析到 317 个有词条的课次（第一册 113、第二册 96、第三册 60、第四册 48）。
- 转换脚本：`tools/build_nce_bank.py`；字段映射为 `unit,word,phonetic,meaning`，课次写作 `Lesson <课号>`，词性并入释义列，音标沿用源站标注。
- 规范化：仅对 5 条含点号的词条做了明确记录的拼写规范化（`Mr.`→`Mr`、`Mrs.`→`Mrs`、`the U.S.`→`the US`、`St.Bernard`→`St Bernard`、`St.Petersbrug`→`St Petersbrug`）；`fossil (man)` 与 `AT&T` 因含软件不支持的字符而跳过。每册内重复单词按软件导入规则保留首次出现。
- 版权说明：《新概念英语》教材词表版权归原教材作者与出版机构所有，这些 CSV 仅供个人非商业学习使用，不应作为商业分发内容。

## 新概念英语学习模块课程数据（app/src/main/assets/nce/）

- 逐句点读数据来源：[iChochy/NCE](https://github.com/iChochy/NCE)（MIT 许可），在线资源位于 `https://nce.mleo.site/NCE{1..4}/` 的 `book.json` 与每课 `.lrc`；LRC 行格式为 `[mm:ss.xx]英文 | 中文`。
- 转换脚本：`tools/build_nce_lessons.py`；原始目录与 LRC 归档在 `tools/upstream/nce/`；脚本过滤了 `Lesson N` 课次行、与标题重复的行和 `Listen to the tape then answer this question.` 引导语，其余逐句保留英文与中文。
- 单词表：复用 `wordbanks/nce/` 的新概念 1-4 册 CSV（来自 newconceptenglish.com，97 版），按课次挂到对应单元；第一册单元合并 1&2、3&4 等两课单词。
- 统计：四册共 276 个单元、5649 条中英对照句子、3519 个单元内去重单词。
- 版权说明：《新概念英语》教材课文、译文与词表版权归原作者与出版机构所有，内置课程数据仅供个人非商业学习使用。

## 引用署名

> 词表与例句整理自 english-starry-sky（wenchester8-droid）。自制例句与翻译采用 CC BY-NC 4.0；引用词光 Word Atlas 的例句采用 CC BY 4.0，版权归 Word Atlas contributors。人教版教材内容版权归人民教育出版社，仅供非营利学习使用。

相关问题请联系上游项目维护者；若你是版权方并认为内容不应收录，请通过上游仓库 Issue 反馈。
