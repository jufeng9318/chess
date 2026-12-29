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

- `core/` — 纯 Java 核心，不依赖 JavaFX / 进程 / 文件 IO / 多线程，可被 TeaVM 编译到 Web：
  - `model/`: `Board` 10×9 网格；`Piece` 带 row/col；`Move` 支持 execute/undo；`MoveValidator` 集中实现所有走子规则（蹩马腿、塞象眼、炮翻山、过河兵、将帅对面、将军检测）。
  - `pieces/`: 各棋子子类，只覆盖 `getChar()` 用于显示。
  - `ai/`: `ChessAI`（单线程 Alpha-Beta + PVS + LMR + 置换表 + Killer/History + 静态搜索）、`Evaluator`、`OpeningBook`、`EndgameTable`、`Difficulty`（EASY=4 / MEDIUM=6 / HARD=10 层，6 秒软时限）、`ChessEngine` / `OurEngine`。
  - `game/`: `GameSession` 无 UI 状态机（PLAYER_TURN → AI_THINKING → GAME_OVER），通过 `GameListener` 通知 UI、通过 `AiRunner` 异步请求 AI。
- `desktop/` — JavaFX 桌面端（离线单机）：
  - `Main`、`view/BoardCanvas`（Canvas 命令式绘制，字体资源在 `desktop/src/main/resources/fonts`）、`view/GameView`。
  - `controller/GameController` 为 `GameSession` 的 JavaFX 适配器；`FxAiRunner` 后台线程搜索 + `Platform.runLater` 回调。
  - `engine/ParallelChessAI` / `ParallelOurEngine`：桌面端 HARD 多线程并行根搜索；`ElephantEyeEngine` 外部 UCCI 引擎适配器（`ProcessBuilder`）。
- `cli/` — `EngineCLI` 命令行协议工具（ucci / setboard / go / bench），供 `test/ucci_benchmark.py` 调用。
- `web/` — TeaVM 把 core 编译为 `web/target/generated-webapp/js/gen/core.js`；`ChessWebBridge` 用 `@JSExport` 暴露 `chessNewGame / chessClickCell / chessUndo / chessRestart / chessGetState / chessApplyAiMove`。

## Key Conventions

- `Color.RED` always moves first and is the human player's side.
- 走子规则全部集中在 `MoveValidator`，不要在棋子类里写规则。
- `Board.copy()` 是网格数组浅拷贝（棋子对象共享引用），`Move.execute/undo` 原地恢复状态，这是有意设计。
- `core` 中不要引入 JavaFX、进程、文件 IO 或 `java.util.concurrent` 线程依赖；桌面端专属能力放 `desktop`（并行搜索在 `desktop/engine/ParallelChessAI`）。
- TeaVM 导出必须用 `org.teavm.jso.JSExport`（`org.teavm.interop.Export` 不会生成 JS 全局函数），导出方法名即 JS 函数名。
