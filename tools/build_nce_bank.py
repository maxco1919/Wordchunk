#!/usr/bin/env python3
"""把公开的新概念英语 97 版按课词表转换成 WordChunk 可导入的 CSV。

数据来源：https://www.newconceptenglish.com/index.php?id=words
原始字段：课次、单词、音标、词性、释义；脚本只做格式规范化，不编造词条或释义。
输出：unit,word,phonetic,meaning（UTF-8 BOM，Excel 与软件均可直接读取）。
"""

from __future__ import annotations

import csv
import html
import json
import re
import sys
import unicodedata
import urllib.request
from collections import Counter
from pathlib import Path

SOURCE_URL = "https://www.newconceptenglish.com/index.php?id=words"
ROOT = Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "wordbanks" / "nce"
CACHE = Path(__file__).resolve().parent / "nce_words.html"

BOOK_NAMES = {
    1: "新概念英语第一册",
    2: "新概念英语第二册",
    3: "新概念英语第三册",
    4: "新概念英语第四册",
}

# 软件校验规则：^[\\p{L}][\\p{L}'’- ]{0,44}$，释义 ≤ 200 字
TERM_ALLOWED_EXTRA = {"'", "’", "-", " "}


def valid_term(term: str) -> bool:
    if not 0 < len(term) <= 45:
        return False
    if not unicodedata.category(term[0]).startswith("L"):
        return False
    return all(
        unicodedata.category(ch).startswith("L") or ch in TERM_ALLOWED_EXTRA
        for ch in term[1:]
    )


# 仅对源表中 7 条含点号/括号/& 的词条做明确记录的拼写规范化；无法规范化的直接跳过。
TERM_NORMALIZATION = {
    "Mr.": "Mr",
    "Mrs.": "Mrs",
    "the U.S.": "the US",
    "St.Bernard": "St Bernard",
    "St.Petersbrug": "St Petersbrug",
}


def clean_term(raw: str) -> str | None:
    term = raw.strip()
    if valid_term(term):
        return term
    if term in TERM_NORMALIZATION:
        candidate = TERM_NORMALIZATION[term]
        return candidate if valid_term(candidate) else None
    return None


def clean_phonetic(raw: str) -> str:
    text = raw.strip()
    text = re.sub(r"\s+", " ", text)
    text = re.sub(r"^\[\s*", "[", text)
    text = re.sub(r"\s*\]$", "]", text)
    return text.replace(" ,", ",")


def clean_meaning(pos: str, meaning: str) -> str:
    pos = pos.strip()
    meaning = meaning.strip()
    combined = f"{pos} {meaning}" if pos else meaning
    return re.sub(r"\s+", " ", combined).strip()


def fetch_html() -> str:
    if CACHE.is_file() and CACHE.stat().st_size > 100_000:
        return CACHE.read_text(encoding="utf-8", errors="replace")
    req = urllib.request.Request(SOURCE_URL, headers={"User-Agent": "WordChunk-bank-builder/1.0"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        data = resp.read()
    CACHE.write_bytes(data)
    return data.decode("utf-8", errors="replace")


def parse_rows(page: str) -> list[dict]:
    rows: list[dict] = []
    for part in re.split(r'(?=<div class="lesson-section" id="lesson-[0-9-]+")', page):
        match = re.search(r'id="lesson-([0-9]+)-([0-9]+)"', part[:300])
        if not match:
            continue
        book, lesson = int(match.group(1)), int(match.group(2))
        for tr in re.findall(r"<tr>(.*?)</tr>", part, re.S):
            tds = re.findall(r"<td[^>]*>(.*?)</td>", tr, re.S)
            if len(tds) != 4:
                continue
            cells = []
            for cell in tds:
                cell = re.sub(r"<button\b.*?</button>", "", cell, flags=re.S)
                cell = html.unescape(re.sub(r"<[^>]+>", "", cell))
                cells.append(re.sub(r"\s+", " ", cell).strip())
            rows.append(
                {
                    "book": book,
                    "lesson": lesson,
                    "word": cells[0],
                    "phonetic": cells[1],
                    "pos": cells[2],
                    "meaning": cells[3],
                }
            )
    return rows


def write_csv(path: Path, entries: list[dict]) -> None:
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(["unit", "word", "phonetic", "meaning"])
        for e in entries:
            writer.writerow([e["unit"], e["word"], e["phonetic"], e["meaning"]])


def main() -> int:
    page = fetch_html()
    raw = parse_rows(page)
    if not raw:
        print("解析不到词条，源页面结构可能已变化", file=sys.stderr)
        return 1

    normalized: list[dict] = []
    skipped: list[dict] = []
    for item in raw:
        term = clean_term(item["word"])
        meaning = clean_meaning(item["pos"], item["meaning"])
        if term is None or not meaning or len(meaning) > 200:
            skipped.append(item)
            continue
        normalized.append(
            {
                "book": item["book"],
                "lesson": item["lesson"],
                "unit": f"Lesson {item['lesson']}",
                "word": term,
                "phonetic": clean_phonetic(item["phonetic"]),
                "meaning": meaning,
            }
        )

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    report: dict = {
        "source": SOURCE_URL,
        "source_rows": len(raw),
        "source_by_book": dict(sorted(Counter(x["book"] for x in raw).items())),
        "normalized_rows": len(normalized),
        "skipped": [{"book": x["book"], "lesson": x["lesson"], "word": x["word"]} for x in skipped],
        "books": {},
    }

    deduped_all: list[dict] = []
    seen_all: set[str] = set()
    for book in (1, 2, 3, 4):
        entries = [e for e in normalized if e["book"] == book]
        seen: set[str] = set()
        deduped: list[dict] = []
        for e in entries:
            key = e["word"].lower()
            if key in seen:
                continue
            seen.add(key)
            deduped.append(e)
        filename = f"{BOOK_NAMES[book]}.csv"
        write_csv(OUT_DIR / filename, deduped)
        report["books"][filename] = {
            "rows": len(deduped),
            "lessons": len({e["lesson"] for e in deduped}),
        }
        for e in deduped:
            key = e["word"].lower()
            if key in seen_all:
                continue
            seen_all.add(key)
            combined = dict(e)
            combined["unit"] = f"{BOOK_NAMES[book][-3:]} {e['unit']}"
            deduped_all.append(combined)

    combined_name = "新概念英语1-4册合订.csv"
    write_csv(OUT_DIR / combined_name, deduped_all)
    report["books"][combined_name] = {
        "rows": len(deduped_all),
        "lessons": len({e["unit"] for e in deduped_all}),
    }

    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
