# 一元一辅切：规则、实现与边界

## 一、口诀与来历

「一元一辅切」是国内自然拼读教学中常用的音节划分口诀，完整说法是 **「一元一辅一刀切，从后往前切」**，也有「一元一辅辅归后，辅前一刀切两半」的说法。它属于**字母层面的辅助工具**，不是语言学意义上的标准音节划分规则。

三步：

1. **找元音**：找出单词里的元音（`a e i o u`，有时 `y`），有几个元音就大致有几个音节；
2. **一元一辅**：从词尾往前，为每个元音向前借一个紧邻的辅音，在该辅音**前面**下刀；
3. **定读音**：把每个音节读出来再连起来。

例：

| 单词 | 元音 | 切分 |
| --- | --- | --- |
| helicopter | e, i, o, e | he·li·cop·ter |
| cucumber | u, u, e | cu·cum·ber |
| badminton | a, i, o | bad·min·ton |
| significant | i, i, i, a | sig·ni·fi·cant |
| sister | i, e | sis·ter |
| happy | a, y | hap·py |

## 二、本项目的实现

代码：`core/phonics/SyllableSplitter.kt`，规则表：`core/phonics/PhonicsRuleSet.kt`。

`split(word)` 返回 `SplitResult`，其中 `cutPositions` 是**允许下刀的字符间隙下标集合**——拼读练习的判分完全以它为准，界面不自行推导切点。

执行顺序：

1. **归一化**：`trim().lowercase()`；含非 `a-z` 字符（连字符、空格、撇号）直接回退为整词一块，并置 `fallback = true`
2. **标元音核**：单元音；元音二合字母（`ai ay au aw ea ee ei eu ew ie io iu oa oe oi oo ou ow oy ue ui ua uo eo`）算一个核；r 音节（`ar er ir or ur`）算一个核；`y` 在词尾、或整词没有其他元音字母时作元音
3. **静音 e**：词尾 `e` 且前一字符是辅音、词长 > 3 时不计入元音核（`cake` 保持一块）
4. **`-Cle` 特判**：形如「辅音 + le」结尾时，末音节 = 该辅音 + `le`，先切一刀，剩余部分继续走常规规则（`ap|ple`、`ta|ble`、`lit|tle`）
5. **从后往前下刀**：遍历非首个元音核，取其左侧紧邻辅音；若该辅音向前构成连缀则整串带走——
   - 双字母连缀：`sh ch th ph wh ck ng gh qu`
   - 三字母连缀：`str spr scr spl shr thr sch`
   - 切点 = 辅音串起点
6. **收束单元**：若取到的辅音单元是 `ck` 或 `x`，切点放在它**之后**（`chick|en`、`box|er`），因为它们在拼读上闭合前一个音节
7. **相邻元音**：前一个元音核一直延伸到待切位置时（`area` 的 `ar` + `ea`），切点落在后一个元音处
8. **完整性自检**：切完必须能原样拼回，且没有空块；否则 `fallback = true` 返回整词一块

## 三、单测锁定的用例

`app/src/test/java/com/wordchunk/SyllableSplitterTest.kt` 里逐条断言：

```
helicopter → he|li|cop|ter        significant → sig|ni|fi|cant
cucumber   → cu|cum|ber           banana      → ba|na|na
badminton  → bad|min|ton          computer    → com|pu|ter
apple      → ap|ple               table       → ta|ble
little     → lit|tle              sister      → sis|ter
happy      → hap|py               construction→ con|struc|tion
teacher    → tea|cher             chicken     → chick|en
cake       → cake（单音节）
```

另有两条性质测试：所有样本 `joinToString("") == 原词`、无空块。

## 四、已知边界（重要，不要当成缺陷）

1. **不保证与音标逐音节对齐。** 英语多音节词里大量元音会弱读成 /ə/，这在字母层面看不出来。口诀对 2~3 音节的常用词比较可靠，长词容易偏。
2. **`-tion` / `-sion` 一类后缀**按连缀处理，不追求与音标对齐。
3. **分块发音是近似。** 音节块交给系统 TTS 单独朗读，`helicopter` 的 `ter` 会被读成重读，而真实发音里是弱读。界面上已明确写出「分块发音为近似参考，重音与弱读以整词发音为准」，不做过度承诺。
4. **不做音素级合成。** TTS 无法稳定朗读单个音素，强行拼接会得到错误读音，因此没有实现「逐音素拼读」。
5. **部分特例仍会切错**，例如 `create` 因静音 e 规则会合并成一个块。这类词会以 `fallback` 或错误切分呈现，用户可以在练习态看出差异——这是当前版本的已知取舍。

## 五、扩展方式

- 想加新特例：优先改 `PhonicsRuleSet` 的集合，而不是在算法里堆 `if`；
- 改完必须同步 `SyllableSplitterTest` 与本文档的用例表；
- 若要接入真正的音节划分（如基于发音词典的 hyphenation），替换 `SyllableSplitter` 的实现即可，`SplitResult` 契约不变，界面无需改动。
