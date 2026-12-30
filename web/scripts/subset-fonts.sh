#!/usr/bin/env bash
# 从桌面端字体子集化 Web 端棋子字体（woff2），仅保留棋盘所需汉字。
# 依赖：fonttools（pip install fonttools brotli）
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
SRC_DIR="$ROOT_DIR/desktop/src/main/resources/fonts"
OUT_DIR="$ROOT_DIR/web/src/main/webapp/fonts"
CHARS="帥將仕士相象馬車砲炮兵卒楚河漢界"

mkdir -p "$OUT_DIR"
pyftsubset "$SRC_DIR/simkai.ttf" --text="$CHARS" --flavor=woff2 --output-file="$OUT_DIR/xiangqi-kai.woff2"
pyftsubset "$SRC_DIR/simfang.ttf" --text="$CHARS" --flavor=woff2 --output-file="$OUT_DIR/xiangqi-fang.woff2"
echo "Generated: $OUT_DIR/xiangqi-kai.woff2, $OUT_DIR/xiangqi-fang.woff2"
