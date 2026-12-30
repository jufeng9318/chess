# Design: complete-web-client

## 架构

```
index.html
  ├─ js/gen/core.js        TeaVM 编译的 core（GameSession / MoveValidator / ChessAI / FenCodec）
  ├─ js/board.js           Canvas 绘制（无业务状态）
  ├─ js/app.js             主线程控制器：调桥接函数 → 渲染 → 触发 Worker
  ├─ js/ai-worker.js       Worker：importScripts('gen/core.js')，执行 chessFindBestMove
  └─ fonts/*.woff2         子集化字体
```

- **主线程**：通过 `ChessWebBridge` 持有唯一 `GameSession`；每次操作后拿到状态 JSON 并重绘。
- **Worker**：只做纯计算，不保存对局状态。消息格式：
  - 请求：`{ type: "ai", requestId, fen, color: "RED"|"BLACK", difficulty: 0|1|2 }`
  - 响应：`{ type: "aiResult", requestId, fromRow, fromCol, toRow, toCol }`（失败时为 `move: null`）
- **桥接新增**：
  - `chessPendingAiRequest()`：若当前 `state=AI_THINKING` 且尚无已派发请求，返回 `{requestId, fen, color, difficulty}`；否则返回空串。主线程在每次调用桥接方法后检查一次即可，无需 Java→JS 回调。
  - `chessApplyAiResult(requestId, fr, fc, tr, tc)`：校验 `requestId` 为最新请求且 `state=AI_THINKING` 后调用 `GameSession.applyAiMove`。
  - `chessFindBestMove(fen, colorIndex, difficultyIndex)`：Worker 专用，解析 FEN → `Board`，调用 `new ChessAI(difficulty).getBestMove(board, color)`，返回 JSON `{fromRow,fromCol,toRow,toCol}` 或 `{}`。
- **FEN**：`FenCodec` 放在 `core/.../model/`，格式与 `ElephantEyeEngine.toFen` 一致（10 行 9 列，`r/n/b/a/k/c/p` 小写黑、大写红，空格后用 `w`/`b` 表示轮走方，可带半回合计数）。提供 `parse(String)` 与 `format(Board, Color)`，供 Worker、桥接与后续棋谱功能复用。

## 渲染

- 移植 `desktop/.../view/BoardCanvas.java` 的绘制逻辑到 `board.js`：逻辑坐标 560×620，`CELL=60`、`PADDING=40`；根据 `devicePixelRatio` 设置 canvas 实际像素并用 `ctx.scale` 保持清晰。
- 点击换算：`row = round((y - PADDING) / CELL)`，`col = round((x - PADDING) / CELL)`；通过 `getBoundingClientRect()` 把屏幕坐标映射到逻辑坐标。
- 新增绘制：最后一步 `from/to` 标记、被将军方将帅红色高亮、结束浮层（DOM 覆盖层，不阻塞）。
- 字体：用 `fonttools pyftsubset` 从 `desktop/src/main/resources/fonts/{simkai,simfang}.ttf` 抽取棋子与界面用字，输出 woff2 到 `web/src/main/webapp/fonts/`，体积控制在百 KB 级；加载失败回退 `KaiTi/FangSong/serif`。

## 交互与状态

- 页面加载：`chessNewGame(难度)` → 渲染。
- 点击：`chessClickCell(row, col)` → 渲染；若返回 `aiPending=true` 则向 Worker 派发请求并显示“AI思考中...”。
- Worker 返回：`chessApplyAiResult(requestId, ...)` → 渲染；若 `gameOver` 非空显示浮层。
- 新游戏/切换难度：`chessRestart(idx)`；同时 `worker` 中未完成结果因 `requestId` 不匹配被丢弃（Worker 无法中途打断搜索，可接受最长约 8 秒的废弃计算；重开时也可直接 `terminate()` 并重建 Worker 以立即取消）。
- 悔棋：`chessUndo()`；思考中由 `GameSession` 拒绝，按钮置灰。
- 音效：WebAudio 合成短音（走子、吃子、将军、胜负），无外部音频文件；开关存 `localStorage`。
- 设置：`localStorage` 保存难度、音效开关。

## PWA 与部署

- `manifest.json`：名称、图标（可用内联 SVG 或简单 PNG）、`display: standalone`。
- `sw.js`：安装时缓存 `index.html`、`css/style.css`、`js/*.js`、`js/gen/core.js`、字体；`fetch` 走 cache-first，版本号变更时清旧缓存。
- 纯静态部署，无需后端；本地验证用静态服务器（`file://` 不支持 Worker/模块/WASM）。

## 风险与取舍

- 单线程 `ChessAI` 在浏览器中 6 秒/步，HARD 中局深度可能偏浅；M5 再优化时间管理与搜索性能。
- Worker 搜索期间无法响应取消消息，采用 `terminate()` 重建 Worker 或丢弃过期 `requestId` 两种策略。
- 字体子集化需要构建前执行（可写成脚本并在 README 说明）；若未执行则回退系统字体。
