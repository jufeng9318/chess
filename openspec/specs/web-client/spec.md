# web-client 规范（基线）

## Requirements

### Requirement: TeaVM 编译 core
`web` 模块 SHALL 使用 `teavm-maven-plugin` 将 `core` 编译为 `web/target/generated-webapp/js/gen/core.js`（`jsModuleType=NONE`、`optimizationLevel=SIMPLE`），并把 `web/src/main/webapp` 复制到 `web/target/generated-webapp`。

#### Scenario: 构建产物
- **WHEN** 执行 `mvn -pl web -am package`
- **THEN** 生成 `js/gen/core.js`，其中包含 `chessVersion`、`chessNewGame` 等全局导出函数

### Requirement: 桥接导出接口
`ChessWebBridge` SHALL 通过 `@JSExport` 暴露 `chessVersion`、`chessNewGame(difficulty)`、`chessRestart(difficulty)`、`chessClickCell(row, col)`、`chessApplyAiMove(fr, fc, tr, tc)`、`chessUndo()`、`chessGetState()`，返回 JSON 字符串。

#### Scenario: 选子与落子
- **WHEN** 在浏览器控制台调用 `chessNewGame(1)` 后依次调用 `chessClickCell(7,1)`、`chessClickCell(7,4)`
- **THEN** 返回 JSON 中 `selected` 为 `{row:7,col:1}`、`validMoves` 非空，落子后 `state=AI_THINKING`、`turn=BLACK`、`status=AI思考中...`

### Requirement: 状态 JSON 结构
状态 JSON SHALL 包含 `state`、`turn`、`status`、`gameOver`、`difficulty`、`canUndo`、`aiPending`、`selected`、`validMoves`、`pieces`（每个棋子含 `row`、`col`、`color`、`type`、`char`）。

#### Scenario: 悔棋后状态
- **WHEN** 应用 AI 着法后调用 `chessUndo()`
- **THEN** 棋盘恢复到玩家走子前，`turn=RED`，`canUndo=false`

### Requirement: AI 调度占位
`ChessWebBridge` 当前使用 `PendingAiRunner` 记录回调但不执行搜索。

#### Scenario: 网页端当前限制
- **WHEN** 玩家在网页端完成一步落子
- **THEN** 状态保持 `AI_THINKING`、`aiPending=true`，直到外部调用 `chessApplyAiMove`（正式 Worker 调度见 `complete-web-client`）
