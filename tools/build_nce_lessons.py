#!/usr/bin/env python3
"""生成新概念英语学习模块的内置课程数据（纯文本 TSV 格式，避免引入 JSON 解析依赖）。

输入：
- tools/upstream/nce/NCE{1..4}_book.json：四册单元目录（来自 iChochy/NCE，MIT）
- tools/upstream/nce/lrc/*.lrc：逐句中英对照与时间戳（来自 https://nce.mleo.site）
- wordbanks/nce/新概念英语第X册.csv：按课次整理的单词语音释义

输出：
- app/src/main/assets/nce/books.txt
- app/src/main/assets/nce/nce1.txt ... nce4.txt
"""

from __future__ import annotations

import csv
import json
import re
from collections import OrderedDict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = ROOT / "tools" / "upstream" / "nce"
LRC_DIR = UPSTREAM / "lrc"
VOCAB_DIR = ROOT / "wordbanks" / "nce"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "nce"

BOOKS = [
    ("nce1", "NCE1", "新概念英语第一册", "First Things First", "英语初阶", "新概念英语第一册.csv"),
    ("nce2", "NCE2", "新概念英语第二册", "Practice and Progress", "实践与进步", "新概念英语第二册.csv"),
    ("nce3", "NCE3", "新概念英语第三册", "Developing Skills", "培养技能", "新概念英语第三册.csv"),
    ("nce4", "NCE4", "新概念英语第四册", "Fluency in English", "流利英语", "新概念英语第四册.csv"),
]

LRC_LINE = re.compile(r"^\[(\d{1,2}):(\d{2})\.(\d{2,3})\](.*)$")
UNIT_PREFIX = re.compile(r"^(\d+)(?:&(\d+))?\.\s*(.*)$")
SKIP_EN = (
    re.compile(r"^Lesson\s+\d+", re.I),
    re.compile(r"^Listen to the tape then answer this question\.?$", re.I),
)


def clean(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip()


def load_vocab(filename: str) -> dict[int, list[tuple[str, str, str]]]:
    lessons: dict[int, list[tuple[str, str, str]]] = {}
    with (VOCAB_DIR / filename).open(encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        for row in reader:
            unit = (row.get("unit") or "").strip()
            match = re.match(r"Lesson\s+(\d+)", unit)
            if not match:
                continue
            number = int(match.group(1))
            phonetic = row["phonetic"].strip()
            if phonetic == "[]":
                phonetic = ""
            lessons.setdefault(number, []).append(
                (row["word"].strip(), phonetic, row["meaning"].strip())
            )
    return lessons


def parse_lrc(path: Path, title: str) -> list[tuple[str, str]]:
    sentences: list[tuple[str, str]] = []
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        match = LRC_LINE.match(raw.strip())
        if not match:
            continue
        text = match.group(4).strip()
        if "|" not in text:
            continue
        en, zh = (clean(part) for part in text.split("|", 1))
        if not en or not zh:
            continue
        if any(p.search(en) for p in SKIP_EN):
            continue
        if en.lower() == title.lower():
            continue
        sentences.append((en, zh))
    return sentences


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    books_meta: list[str] = []
    total_units = total_sentences = total_words = 0

    for book_id, key, title, english, chinese, vocab_name in BOOKS:
        catalog = json.loads((UPSTREAM / f"{key}_book.json").read_text(encoding="utf-8"))
        vocab = load_vocab(vocab_name)
        lines = [f"BOOK\t{book_id}\t{title}\t{english}\t{chinese}"]
        units = catalog.get("units", [])
        empty_word_units: list[str] = []
        unit_sentences = 0
        unit_words = 0

        for index, unit in enumerate(units, start=1):
            filename = unit["filename"]
            match = UNIT_PREFIX.match(filename)
            if not match:
                raise ValueError(f"无法解析单元编号：{filename}")
            nums = [int(match.group(1))]
            if match.group(2):
                nums.append(int(match.group(2)))
            unit_title = clean(match.group(3))
            label = f"Lesson {nums[0]}" if len(nums) == 1 else f"Lesson {nums[0]}–{nums[-1]}"

            sentences = parse_lrc(LRC_DIR / f"{key}__{filename}.lrc", match.group(3))
            if not sentences:
                raise ValueError(f"单元没有逐句内容：{filename}")

            words: "OrderedDict[str, tuple[str, str, str]]" = OrderedDict()
            for number in nums:
                for term, phonetic, meaning in vocab.get(number, []):
                    words.setdefault(term.lower(), (term, phonetic, meaning))
            if not words:
                empty_word_units.append(label)

            lines.append(f"U\t{index}\t{label}\t{unit_title}")
            for term, phonetic, meaning in words.values():
                lines.append(f"W\t{term}\t{phonetic}\t{meaning}")
            for en, zh in sentences:
                lines.append(f"S\t{en}\t{zh}")

            unit_sentences += len(sentences)
            unit_words += len(words)

        out_path = OUT_DIR / f"{book_id}.txt"
        out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
        books_meta.append(f"BOOK\t{book_id}\t{title}\t{english}\t{chinese}\t{len(units)}")
        total_units += len(units)
        total_sentences += unit_sentences
        total_words += unit_words
        print(
            f"{book_id}: units={len(units)} sentences={unit_sentences} words={unit_words} "
            f"zero_word_units={empty_word_units}"
        )

    (OUT_DIR / "books.txt").write_text("\n".join(books_meta) + "\n", encoding="utf-8")
    print(f"TOTAL units={total_units} sentences={total_sentences} words={total_words}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
