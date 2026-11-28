#!/usr/bin/env python3
"""把 english-starry-sky 的例句 JSON 合并进内置人教版 CSV 的 example 列。

来源：https://github.com/wenchester8-droid/english-starry-sky (scripts/examples*.json)
例句许可：自制例句与翻译 CC BY-NC 4.0；引用词光 Word Atlas 部分 CC BY 4.0
         Word Atlas contributors。仅用于个人非商业学习，详见 docs/DATA_SOURCES.md。
该文件在构建期运行，产物是 app/src/main/assets/renjiao/*.csv，不进入运行时代码。

用法：
    python tools/build_examples.py            # 生成并校验
    python tools/build_examples.py --check    # 只校验已有 CSV
"""

import csv
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = ROOT / "tools" / "upstream"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "renjiao"
UNMATCHED = ROOT / "tools" / "unmatched.txt"
VOLUMES = ["7a", "7b", "8a", "8b", "9"]
HEADER = ["unit", "word", "phonetic", "meaning", "example"]
OPEN = "\u27e6"   # ⟦
CLOSE = "\u27e7"  # ⟧


def slugify(word: str) -> str:
    s = word.strip().lower()
    s = re.sub(r"['\u2019]", "", s)
    s = re.sub(r"[^a-z0-9]+", "-", s)
    return s.strip("-")


def candidates(word: str):
    slug = slugify(word)
    out = [slug]
    for suffix in ("-to", "-sb", "-sth", "s"):
        if slug.endswith(suffix) and len(slug) > len(suffix):
            out.append(slug[: -len(suffix)])
    out.append(word.strip().lower())
    seen = set()
    for item in out:
        if item and item not in seen:
            seen.add(item)
            yield item


def clean(text: str) -> str:
    return re.sub(r"\s+", " ", (text or "").strip())


def encode(examples: dict) -> str:
    if not isinstance(examples, dict):
        return ""
    parts = []
    for kind in ("tb", "zk"):
        item = examples.get(kind)
        if not isinstance(item, dict):
            continue
        en = clean(item.get("en", ""))
        zh = clean(item.get("zh", ""))
        if en:
            parts.append(OPEN + en + CLOSE + OPEN + zh + CLOSE)
    return "".join(parts)


def write_csv(path: Path, rows: list, examples: dict) -> tuple:
    matched = 0
    misses = []
    out_rows = []
    for row in rows:
        word = row[1] if len(row) > 1 else ""
        found = None
        used = None
        for key in candidates(word):
            if key in examples:
                found = examples[key]
                used = key
                break
        encoded = encode(found) if found else ""
        if encoded:
            matched += 1
        else:
            misses.append((path.stem, word, used or "no-key"))
        padded = list(row) + [""] * (5 - len(row))
        out_rows.append(padded[:4] + [encoded])
    with path.open("w", encoding="utf-8", newline="") as fh:
        writer = csv.writer(fh, lineterminator="\n", quoting=csv.QUOTE_MINIMAL)
        writer.writerow(HEADER)
        writer.writerows(out_rows)
    return matched, misses


def main() -> int:
    check_only = "--check" in sys.argv
    total = 0
    matched_total = 0
    all_misses = []
    errors = []

    for volume in VOLUMES:
        example_file = UPSTREAM / f"examples{volume}.json"
        csv_file = ASSETS / f"{volume}.csv"
        if not example_file.exists():
            errors.append(f"缺少上游文件：{example_file}")
            continue
        if not csv_file.exists():
            errors.append(f"缺少词库文件：{csv_file}")
            continue
        examples = json.loads(example_file.read_text(encoding="utf-8"))
        with csv_file.open(encoding="utf-8", newline="") as fh:
            rows = list(csv.reader(fh))
        if rows and rows[0][:4] == HEADER[:4]:
            rows = rows[1:]
        else:
            errors.append(f"{csv_file} 表头异常：{rows[:1]}")
            continue

        if not check_only:
            matched, misses = write_csv(csv_file, rows, examples)
        else:
            matched = sum(1 for row in rows if len(row) >= 5 and OPEN in row[4])
            misses = [("check", row[1] if len(row) > 1 else "", "example 为空")
                      for row in rows if len(row) < 5 or not row[4]]

        # 逐行校验：必须是 5 列，例句编码必须成对闭合
        with csv_file.open(encoding="utf-8", newline="") as fh:
            check_rows = list(csv.reader(fh))
        if check_rows[0] != HEADER:
            errors.append(f"{csv_file} 写入后表头不是五列")
        for index, row in enumerate(check_rows[1:], start=2):
            if len(row) != 5:
                errors.append(f"{csv_file}:{index} 列数为 {len(row)}，应为 5")
            field = row[4] if len(row) > 4 else ""
            if field.count(OPEN) != field.count(CLOSE):
                errors.append(f"{csv_file}:{index} 例句括号不成对")

        total += len(rows)
        matched_total += matched
        all_misses.extend(misses)
        print(f"{volume}: {matched}/{len(rows)} 条有例句 ({matched/max(len(rows),1):.1%})")

    rate = matched_total / max(total, 1)
    print(f"合计: {matched_total}/{total} ({rate:.1%})")
    if errors:
        print("校验失败：")
        for error in errors[:30]:
            print("  -", error)
        return 1
    if rate < 0.95:
        print(f"匹配率低于 95%：{rate:.1%}")
        return 2

    UNMATCHED.write_text(
        "\n".join(f"{volume}\t{word}\t{reason}" for volume, word, reason in all_misses) + "\n",
        encoding="utf-8",
    )
    print(f"未匹配清单：{UNMATCHED.relative_to(ROOT)}（{len(all_misses)} 条）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
