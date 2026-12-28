#!/usr/bin/env python3
"""生成新版网页版实际需要的最小字体子集。

原始字体（upstream 里的两款 Noto Sans）合计约 2.5 MB，而运行时只会用到：
  - 题库 / 知识点 / 名词数据（data/*.json）里出现的字符
  - 界面文案（app/src/wasmJsMain/kotlin/**/*.kt）里出现的字符
  - 可打印 ASCII 与常见中英文标点
  - GB2312 一级汉字（用户搜索、存档重命名、反馈输入时可能键入的常用汉字）

把子集结果输出到 experimental/mochi-wasm/fonts/ 并随仓库提交，Gradle 构建时直接复制这两个文件，
不再打包 upstream 的完整字体与示例图片。修改题库或界面文案后重新运行本脚本即可：

    pip install fonttools
    python experimental/mochi-wasm/tools/subset_fonts.py

依赖：fontTools（pyftsubset 命令行工具随 fonttools 一起安装）。
"""
from __future__ import annotations

import glob
import os
import subprocess
import sys
import tempfile

from fontTools.ttLib import TTFont

HERE = os.path.dirname(os.path.abspath(__file__))
PROJECT = os.path.dirname(HERE)                      # experimental/mochi-wasm
REPO = os.path.dirname(os.path.dirname(PROJECT))     # 仓库根目录
OUT_DIR = os.path.join(PROJECT, "fonts")

SOURCES = [
    # (原始字体, 输出文件名)
    (
        os.path.join(PROJECT, "upstream/example-web/resources/font/noto_sans_common.ttf"),
        "noto_sans_common.ttf",
    ),
    (
        os.path.join(PROJECT, "upstream/example/src/commonMain/composeResources/files/font/noto_sans.ttf"),
        "noto_sans.ttf",
    ),
]


def gb2312_level1() -> set[str]:
    chars: set[str] = set()
    for hi in range(0xB0, 0xD8):
        for lo in range(0xA1, 0xFF):
            try:
                chars.add(bytes([hi, lo]).decode("gb2312"))
            except UnicodeDecodeError:
                pass
    return chars


def wanted_chars() -> set[str]:
    chars: set[str] = set()
    for path in glob.glob(os.path.join(REPO, "data", "*.json")):
        with open(path, encoding="utf-8") as fh:
            chars |= set(fh.read())
    for path in glob.glob(
        os.path.join(PROJECT, "app/src/wasmJsMain/kotlin/**/*.kt"), recursive=True
    ):
        with open(path, encoding="utf-8") as fh:
            chars |= set(fh.read())
    chars |= {chr(c) for c in range(0x20, 0x7F)}
    chars |= set("，。、；：？！“”‘’（）《》【】〈〉—…·～￥％＃＠＆＊＋－＝／＼｜•–「」『』〔〕")
    chars |= gb2312_level1()
    return {c for c in chars if c not in "\r\n\t"}


def main() -> int:
    wanted = wanted_chars()
    os.makedirs(OUT_DIR, exist_ok=True)
    failed = False
    for src, out_name in SOURCES:
        if not os.path.exists(src):
            print(f"[skip] 找不到原始字体：{src}（需要先克隆 upstream，见 README）", file=sys.stderr)
            failed = True
            continue
        cmap = set(TTFont(src).getBestCmap().keys())
        keep = "".join(sorted(c for c in wanted if ord(c) in cmap))
        out_path = os.path.join(OUT_DIR, out_name)
        text_file = os.path.join(tempfile.gettempdir(), "junli-font-chars.txt")
        with open(text_file, "w", encoding="utf-8") as fh:
            fh.write(keep)
        subprocess.run(
            [
                "pyftsubset", src,
                f"--text-file={text_file}",
                f"--output-file={out_path}",
                "--layout-features=*",
                "--no-hinting",
                "--name-IDs=*",
                "--notdef-outline",
                "--recommended-glyphs",
            ],
            check=True,
        )
        print(f"{out_name}: {len(keep)} 字符, {os.path.getsize(src)} -> {os.path.getsize(out_path)} 字节")
    # 提示数据中两款字体都没有字形的字符（无法通过子集修复，需要另补字形）
    covered: set[int] = set()
    for src, _ in SOURCES:
        if os.path.exists(src):
            covered |= set(TTFont(src).getBestCmap().keys())
    missing = sorted(c for c in wanted if ord(c) not in covered and ord(c) > 0x7F)
    if missing:
        print("两款原始字体都缺少字形：" + " ".join(missing))
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
