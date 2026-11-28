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

## 引用署名

> 词表与例句整理自 english-starry-sky（wenchester8-droid）。自制例句与翻译采用 CC BY-NC 4.0；引用词光 Word Atlas 的例句采用 CC BY 4.0，版权归 Word Atlas contributors。人教版教材内容版权归人民教育出版社，仅供非营利学习使用。

相关问题请联系上游项目维护者；若你是版权方并认为内容不应收录，请通过上游仓库 Issue 反馈。
