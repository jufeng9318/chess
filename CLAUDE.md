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
mvn test                            # 运行全部模块单元测试（JUnit 5）
mvn clean package                   # 构建全部模块 + 测试 + TeaVM 生成 web/target/generated-webapp/js/gen/core.js
mvn -pl desktop -am install -DskipTests
mvn -pl desktop javafx:run          # 启动桌面端（推荐）
mvn -pl desktop exec:java           # 或者用 exec 插件启动（需先 install）
mvn -pl cli exec:java               # 运行引擎 CLI 工具（ucci/setboard/setside/go/bench/quit）

# Web 端本地预览（Worker / Service Worker 需 HTTP，不能 file://）
cd web/target/generated-webapp && python3 -m http.server 8765
# 浏览器打开 http://127.0.0.1:8765/
```

CI 位于 `.github/workflows/ci.yml`：push 到 `master` 或 PR 时在 JDK 17 下执行 `mvn -B clean package`，并校验 `web/target/generated-webapp/js/gen/core.js` 存在。

## Architecture

Multi-module Maven project. Packages stay under `com.chess.*`.

- `core/` — 纯 Java 核心，不依赖 JavaFX / 进程 / 文件 IO / 多线程，可被 TeaVM 编译到 Web：
  - `model/`: `Board` 10×9 网格；`Piece` 带 row/col；`Move` 支持 execute/undo；`MoveValidator` 集中实现所有走子规则（蹩马腿、塞象眼、炮翻山、过河兵、将帅对面、将军检测）；`FenCodec` 负责 FEN 导入导出。
  - `pieces/`: 各棋子子类，只覆盖 `getChar()` 用于显示。
  - `ai/`: `ChessAI`（单线程 Alpha-Beta + PVS + LMR + 置换表 + Killer/History + 静态搜索 + 期望窗口）、`Evaluator`、`OpeningBook`、`EndgameTable`、`PositionAnalyzer` / `RecordAnalysis`（复盘分析）、`Difficulty`（EASY/MEDIUM/HARD；`ChessAI` 映射深度 4/6/10，软时限 6 秒、硬时限 8 秒）、`ChessEngine` / `OurEngine`。
  - `game/`: `GameSession` 无 UI 状态机（PLAYER_TURN → AI_THINKING → GAME_OVER，含重复局面/60 回合/长将/认输/和棋，以及残局 `startFrom/startPuzzle/requestHint` 流程），通过 `GameListener` 通知 UI、通过 `AiRunner` 异步请求 AI；`GameRecord` / `MoveRecord` / `ChineseNotation` / `PositionKey` 支持棋谱、中文记谱与复盘；`game/puzzle/` 提供 `Puzzle` / `PuzzleCodec` / `PuzzleLibrary`，关卡数据在 `core/src/main/resources/puzzles/classic.txt`（12 关，`PuzzleValidationTest` 校验解法合法性）。
- `desktop/` — JavaFX 桌面端（离线单机）：
  - `Main`、`view/BoardCanvas`（Canvas 命令式绘制，字体资源在 `desktop/src/main/resources/fonts`）、`view/GameView`。
  - `controller/GameController` 为 `GameSession` 的 JavaFX 适配器；`FxAiRunner` 后台线程搜索 + `Platform.runLater` 回调；`analysis/RecordAnalyzer` 后台分析。
  - `store/RecordStore` 负责 `~/.xiangqi/` 下的棋谱与最近对局存取；`store/PuzzleProgressStore` 负责 `~/.xiangqi/puzzle-progress.properties` 残局进度与最佳星级；`view/PuzzleView` 为残局闯关窗口（复用 `BoardCanvas` + `GameController`，支持提示高亮/重来/星级结算）。
  - `engine/ParallelChessAI` / `ParallelOurEngine`：桌面端 HARD 多线程并行根搜索；`EngineSettings` / `ExternalOrInternalEngine` 管理外部引擎配置与失败回退；`ElephantEyeEngine` 为外部 UCCI 引擎适配器（`ProcessBuilder`）。
- `cli/` — `EngineCLI` 命令行协议工具（ucci / setboard / setside / go / bench / quit），供 `test/ucci_benchmark.py` 调用。
- `web/` — TeaVM 把 core 编译为 `web/target/generated-webapp/js/gen/core.js`；`ChessWebBridge` 用 `@JSExport` 暴露 `chessNewGame / chessRestart / chessClickCell / chessApplyAiMove / chessUndo / chessResign / chessAgreeDraw / chessGetState / chessPendingAiRequest / chessApplyAiResult / chessFindBestMove / chessExportRecord / chessLoadRecord / chessImportFen / chessExportFen / chessReplayState / chessAnalyzePly / chessLoadPuzzles / chessStartPuzzle / chessHint / chessPuzzleState`。前端 JS 在 `web/src/main/webapp/js/{board,app,ai-worker}.js`，AI 在 Web Worker 中单线程运行；残局关卡由 `web/pom.xml` 从 core 资源复制到 `generated-webapp/puzzles/classic.txt`，前端通过 `fetch('puzzles/classic.txt')` 加载，进度存 `localStorage` 的 `xiangqi.puzzles`。
  - 手机端适配在 `web/src/main/webapp/css/style.css`（≤640px / ≤360px 断点、`env(safe-area-inset-*)` 安全区、42–44px 触控高度）；`index.html` 的 `#more-toggle` + `#toolbar-more` 在窄屏折叠次要操作，`app.js` 负责展开/收起。修改 `index.html`/`css`/`js` 等静态资源后，需递增 `sw.js` 的 `CACHE_NAME`。

## Key Conventions

- `Color.RED` always moves first and is the human player's side.
- 走子规则全部集中在 `MoveValidator`，不要在棋子类里写规则。
- `Board.copy()` 是网格数组浅拷贝（棋子对象共享引用），`Move.execute/undo` 原地恢复状态，这是有意设计。
- `core` 中不要引入 JavaFX、进程、文件 IO 或 `java.util.concurrent` 线程依赖；桌面端专属能力放 `desktop`（并行搜索在 `desktop/engine/ParallelChessAI`）。
- TeaVM 导出必须用 `org.teavm.jso.JSExport`（`org.teavm.interop.Export` 不会生成 JS 全局函数），导出方法名即 JS 函数名；`core` 新增代码需保持 TeaVM 兼容。
- 提交信息遵循 Conventional Commits：`<type>(<scope>): <摘要>`（如 `fix(ai): ...`、`docs: ...`）。
- 不要提交构建产物、日志、`.uploads/` 下的截图或临时二进制文件；`.gitignore` 已忽略 `target/`、`.uploads/`、`*.log`、`game-running.png`。
- 功能开发在 `trae/agent-*` 分支进行，完成后合并到 `master` 并推送；OpenSpec 变更完成后归档到 `openspec/changes/archive/` 并合并 delta specs 到 `openspec/specs/`，同时同步 README / CLAUDE。
