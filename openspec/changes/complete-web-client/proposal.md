# Change: complete-web-client

## Why

第 3 步已打通 TeaVM 编译链路，但网页端目前只有测试页：`ChessWebBridge.PendingAiRunner` 只记录回调、从不执行搜索，玩家走一步后状态会永久停在 `AI_THINKING`；也没有棋盘绘制与操作界面。目标是让网页端成为真正可用的单机象棋客户端，并与桌面端共用 `GameSession` 与 `ChessAI`。

## What Changes

- 新增 `core` 的 FEN 编解码工具 `FenCodec`，用于桌面/Web 传局面、Worker 搜索以及后续棋谱导入导出。
- 扩展 `ChessWebBridge`：状态 JSON 增加 `fen`、`lastMove`、`inCheck`、`playerColor`；新增 `chessPendingAiRequest()` 与 `chessApplyAiResult(requestId, ...)` 以支持 Worker 异步应招；暴露 `chessResign()`、`chessAgreeDraw()`（依赖 M1）。
- 新增 Web 前端：
  - `js/board.js`：Canvas 2D 绘制棋盘、楚河汉界、炮/兵位标记、棋子（楷体/仿宋子集字体）、选中框、落点提示、最后一步高亮、将军高亮。
  - `js/app.js`：加载 core.js、维护界面状态、处理鼠标/触摸点击、控制栏（新游戏/难度/悔棋/认输/和棋/音效）、结束浮层、设置持久化。
  - `js/ai-worker.js`：在 Web Worker 中加载 core.js，调用单线程 `ChessAI` 计算着法，消息带 `requestId`。
  - 字体子集化（woff2）与 `@font-face`。
  - 响应式布局（Canvas 逻辑尺寸 560×620，按容器与 DPR 缩放，支持触屏）。
  - PWA：`manifest.json` + Service Worker 缓存静态资源，支持离线打开。
- 替换 `web/src/main/webapp/index.html` 测试页为正式界面。

## Impact

- 能力：`web-client`、`game-session`（桥接接口）、`rules-engine`（新增 FEN 编解码）
- 代码：`core/.../model/FenCodec.java`、`web/src/main/java/com/chess/web/ChessWebBridge.java`、`web/src/main/webapp/{index.html,css/style.css,js/*,fonts/*,manifest.json,sw.js}`、`web/pom.xml`（字体子集构建说明）
- 非目标（留待后续变更）：执黑/棋盘翻转、本地双人、主题系统、棋谱与复盘（M3）、残局闯关（M4）。
