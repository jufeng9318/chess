# Tasks: complete-web-client

## 1. core：FEN 编解码

- [ ] 1.1 新增 `core/.../model/FenCodec.java`：`format(Board, Color)` 与 `parse(String)`，与 `ElephantEyeEngine.toFen` 格式一致
- [ ] 1.2 新增 `FenCodecTest`：标准开局往返、带子力局面往返、非法 FEN 抛异常

## 2. 桥接扩展

- [ ] 2.1 `ChessWebBridge` 状态 JSON 增加 `fen`、`lastMove`（无则为 null）、`inCheck`、`playerColor`
- [ ] 2.2 实现 `chessPendingAiRequest()`：返回待派发的 `{requestId, fen, color, difficulty}` 或空串
- [ ] 2.3 实现 `chessApplyAiResult(requestId, fr, fc, tr, tc)`：校验 requestId 与状态后应用着法
- [ ] 2.4 实现 `chessFindBestMove(fen, colorIndex, difficultyIndex)`：解析 FEN 并调用单线程 `ChessAI`，返回着法 JSON
- [ ] 2.5 暴露 `chessResign()` 与 `chessAgreeDraw()`（依赖 M1 的 `GameSession` API）
- [ ] 2.6 确认 `mvn -pl web -am package` 生成包含新导出函数的 `core.js`

## 3. Canvas 前端

- [ ] 3.1 新增 `js/board.js`：移植棋盘背景、网格、九宫、楚河汉界、炮/兵位标记
- [ ] 3.2 绘制棋子（红楷体/黑仿宋）与内圈装饰，按 DPR 缩放
- [ ] 3.3 绘制选中金框、合法落点（绿点/红圈吃子）、最后一步标记、将军高亮
- [ ] 3.4 子集化字体到 `web/src/main/webapp/fonts/` 并在 CSS 中 `@font-face` 加载（附生成脚本说明）

## 4. 页面交互

- [ ] 4.1 重写 `index.html` 与 `css/style.css`：工具栏（难度、新游戏、悔棋、认输、和棋、音效）+ 棋盘 + 状态栏 + 结束浮层
- [ ] 4.2 新增 `js/app.js`：初始化、点击/触摸换算、调用桥接并渲染
- [ ] 4.3 连接 Worker：`chessPendingAiRequest()` → `postMessage` → 返回后 `chessApplyAiResult`
- [ ] 4.4 新游戏/难度切换/悔棋/认输/和棋按钮逻辑与禁用状态
- [ ] 4.5 结束浮层（胜负/和棋文案）与“再来一局”
- [ ] 4.6 音效（WebAudio 合成）与开关；`localStorage` 保存难度与音效设置

## 5. Worker

- [ ] 5.1 新增 `js/ai-worker.js`：`importScripts('js/gen/core.js')`，处理 `{type:"ai"}` 消息并调用 `chessFindBestMove`
- [ ] 5.2 主线程实现 requestId 校验；重开时 `terminate()` 并重建 Worker 以立即取消搜索

## 6. 响应式与 PWA

- [ ] 6.1 棋盘按容器宽度自适应缩放，触屏点击可用，`touch-action: manipulation`
- [ ] 6.2 新增 `manifest.json` 与 `sw.js`，缓存全部静态资源，支持离线打开
- [ ] 6.3 README 补充 Web 端构建与本地预览命令

## 7. 验证

- [ ] 7.1 浏览器实测：新局→选子→落子→AI 应招→悔棋→认输/和棋→重开，全流程无报错
- [ ] 7.2 浏览器实测：AI 思考时重开/悔棋不出现错乱着法；移动端视口布局正常
- [ ] 7.3 离线验证：首次加载后断网刷新仍可开局与对弈
- [ ] 7.4 `mvn clean package` 成功，归档并合并 delta specs
