# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run

**Requires Java 17** (system default may be Java 8). Set `JAVA_HOME` before running Maven:

```bash
# Windows
set JAVA_HOME="C:\Program Files\Java\jdk-17"
set PATH="%JAVA_HOME%\bin;%PATH%"

# Linux/macOS
export JAVA_HOME="/usr/lib/jvm/java-17"
export PATH="$JAVA_HOME/bin:$PATH"
```

```bash
mvn compile                         # 编译全部模块
mvn -pl desktop -am install -DskipTests
mvn -pl desktop javafx:run          # 启动桌面端（推荐）
mvn -pl desktop exec:java           # 或者用 exec 插件启动（需先 install）
mvn -pl cli exec:java               # 运行引擎 CLI 工具
```

## Architecture

Multi-module Maven project. Packages stay under `com.chess.*`.

- `core/` — 纯 Java 核心，不依赖 JavaFX / 进程 / 文件 IO，可被 TeaVM 编译到 Web：
  - `model/`: `Board` 10×9 网格；`Piece` 带 row/col；`Move` 支持 execute/undo；`MoveValidator` 集中实现所有走子规则（蹩马腿、塞象眼、炮翻山、过河兵、将帅对面、将军检测）。
  - `pieces/`: 各棋子子类，只覆盖 `getChar()` 用于显示。
  - `ai/`: `ChessAI`（Alpha-Beta + PVS + LMR + 置换表 + Killer/History + 静态搜索，HARD 下多线程并行根搜索）、`Evaluator`、`OpeningBook`、`EndgameTable`、`Difficulty`（EASY=4 / MEDIUM=6 / HARD=10 层，6 秒软时限）、`ChessEngine` / `OurEngine`。
- `desktop/` — JavaFX 桌面端（离线单机）：
  - `Main`、`view/BoardCanvas`（Canvas 命令式绘制，字体资源在 `desktop/src/main/resources/fonts`）、`view/GameView`。
  - `controller/GameController` 状态机（PLAYER_TURN → AI_THINKING → GAME_OVER），AI 跑在后台线程，结果经 `Platform.runLater` 回主线程。
  - `engine/ElephantEyeEngine` 外部 UCCI 引擎适配器（`ProcessBuilder`，仅桌面端）。
- `cli/` — `EngineCLI` 命令行协议工具（ucci / setboard / go / bench），供 `test/ucci_benchmark.py` 调用。

## Key Conventions

- `Color.RED` always moves first and is the human player's side.
- 走子规则全部集中在 `MoveValidator`，不要在棋子类里写规则。
- `Board.copy()` 是网格数组浅拷贝（棋子对象共享引用），`Move.execute/undo` 原地恢复状态，这是有意设计。
- `core` 中不要引入 JavaFX、进程、文件 IO 或 `java.util.concurrent` 线程依赖；桌面端专属能力放 `desktop`。
