# web-client 规范（基线）

## Requirements

### Requirement: TeaVM 编译 core
`web` 模块 SHALL 使用 `teavm-maven-plugin` 将 `core` 编译为 `web/target/generated-webapp/js/gen/core.js`（`jsModuleType=NONE`、`optimizationLevel=SIMPLE`），并把 `web/src/main/webapp` 复制到 `web/target/generated-webapp`。

#### Scenario: 构建产物
- **WHEN** 执行 `mvn -pl web -am package`
- **THEN** 生成 `js/gen/core.js`，其中包含 `chessVersion`、`chessNewGame` 等全局导出函数

### Requirement: 桥接导出接口
`ChessWebBridge` SHALL 通过 `@JSExport` 暴露 `chessVersion`、`chessNewGame(difficulty)`、`chessRestart(difficulty)`、`chessClickCell(row, col)`、`chessApplyAiMove(fr, fc, tr, tc)`、`chessUndo()`、`chessGetState()`、`chessPendingAiRequest()`、`chessApplyAiResult(requestId, fr, fc, tr, tc)`、`chessFindBestMove(fen, colorIndex, difficultyIndex)`、`chessResign()`、`chessAgreeDraw()`，返回 JSON 字符串或空串。

#### Scenario: 选子与落子
- **WHEN** 在浏览器控制台调用 `chessNewGame(1)` 后依次调用 `chessClickCell(7,1)`、`chessClickCell(7,4)`
- **THEN** 返回 JSON 中 `selected` 为 `{row:7,col:1}`、`validMoves` 非空，落子后 `state=AI_THINKING`、`turn=BLACK`、`status=AI思考中...`

#### Scenario: 认输与和棋导出
- **WHEN** 玩家回合调用 `chessResign()` 或 `chessAgreeDraw()`
- **THEN** 返回状态为 `GAME_OVER`，`gameOver` 分别为 `你已认输，AI 获胜！` 与 `双方同意和棋！`

### Requirement: 状态 JSON 结构
状态 JSON SHALL 包含 `state`、`turn`、`playerColor`、`status`、`gameOver`、`difficulty`、`canUndo`、`aiPending`、`inCheck`、`fen`、`lastMove`（无则为 null）、`selected`、`validMoves`、`pieces`（每个棋子含 `row`、`col`、`color`、`type`、`char`）。

#### Scenario: 悔棋后状态
- **WHEN** 应用 AI 着法后调用 `chessUndo()`
- **THEN** 棋盘恢复到玩家走子前，`turn=RED`，`canUndo=false`，`lastMove` 回退到上一步或 null

### Requirement: FEN 编解码
`core` SHALL 提供 `FenCodec.format(Board, Color)` 与 `FenCodec.parse(String)`，支持标准开局与任意合法局面的往返转换。

#### Scenario: 标准开局往返
- **WHEN** 对 `new Board()` 执行 `init()` 后调用 `format` 再用 `parse` 解析
- **THEN** 得到的棋盘与轮走方和原局面完全一致

#### Scenario: 非法 FEN 拒绝
- **WHEN** 传入行数不为 10 或字符非法的 FEN
- **THEN** 抛出 `IllegalArgumentException`

### Requirement: 棋盘渲染
网页端 SHALL 使用 Canvas 2D 绘制棋盘、九宫、楚河汉界、炮/兵位标记与全部棋子，并随容器宽度与设备像素比自适应缩放。

#### Scenario: 初始画面
- **WHEN** 打开网页端
- **THEN** 显示标准开局 32 枚棋子，红方在下，棋盘完整可见且不因窗口缩小而裁切

#### Scenario: 高亮反馈
- **WHEN** 玩家选中棋子
- **THEN** 选中棋子显示金框，合法空位显示绿点，可吃子位置显示红圈；走子后显示最后一步标记

#### Scenario: 将军提示
- **WHEN** 一方被将军
- **THEN** 被将军方的将/帅显示红色高亮，状态栏显示 `将军！`

### Requirement: 网页交互与对局控制
网页端 SHALL 支持鼠标与触摸点击选子/落子，并提供难度选择、新游戏、悔棋、认输、和棋、音效开关与状态栏；对局结束显示非阻塞浮层。

#### Scenario: 完整走子流程
- **WHEN** 玩家点击己方棋子再点击合法落点
- **THEN** 棋子移动，状态变为 `AI思考中...`，随后 AI 应招并回到 `红方回合`

#### Scenario: 思考中限制操作
- **WHEN** AI 思考中玩家点击悔棋
- **THEN** 不执行悔棋，按钮保持禁用或给出无操作反馈

#### Scenario: 对局结束
- **WHEN** 将死、困毙、认输、和棋或限着触发结束
- **THEN** 显示对应结束文案的浮层，并提供“再来一局”按钮

### Requirement: Web Worker AI
网页端 SHALL 在 Web Worker 中执行 AI 搜索，主线程不阻塞；请求与响应 SHALL 携带 `requestId`，过期结果 SHALL 被丢弃。

#### Scenario: 不阻塞界面
- **WHEN** AI 正在搜索
- **THEN** 页面仍可点击按钮、滚动与重绘

#### Scenario: 重开丢弃过期结果
- **WHEN** AI 搜索期间点击“新游戏”
- **THEN** 旧搜索结果不会落到新棋盘上，新局保持玩家回合

### Requirement: 离线与设置持久化
网页端 SHALL 提供 PWA manifest 与 Service Worker 缓存，并将界面设置（难度、音效开关）保存到 `localStorage`。

#### Scenario: 离线打开
- **WHEN** 首次加载完成后断网并刷新页面
- **THEN** 页面、字体、core.js 仍可加载并可完成人机对局

#### Scenario: 记住设置
- **WHEN** 玩家将难度改为 HARD 并刷新页面
- **THEN** 新页面默认难度仍为 HARD
