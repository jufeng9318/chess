# Tasks: add-endgame-puzzles

## 1. core：关卡模型与解析

- [ ] 1.1 新增 `Puzzle`、`PuzzleCodec`（行式文本解析）与 `PuzzleLibrary`（加载/按难度分组）
- [ ] 1.2 新增 `core/src/main/resources/puzzles/classic.txt`，首批 10–20 关（含 FEN、玩家执方、步数限制、解法、提示）
- [ ] 1.3 新增 `PuzzleCodecTest` 与关卡校验测试：逐关执行解法序列，断言最终对方无合法着法且步数不超限
- [ ] 1.4 校验失败时输出具体关卡 id 与原因

## 2. GameSession 扩展

- [ ] 2.1 支持 `startFrom(fen, playerColor, difficulty, playerMoveLimit)`，保留原构造器
- [ ] 2.2 玩家执黑时 AI 先行并正确切换回合
- [ ] 2.3 玩家步数达到上限且未结束时判失败并触发 `onGameOver`
- [ ] 2.4 补充单测：执黑先行、步数上限、过关/失败判定

## 3. 提示逻辑

- [ ] 3.1 跟踪解法进度与偏离状态
- [ ] 3.2 未偏离时返回下一着解法；偏离时回退到 `ChessAI` 推荐着法
- [ ] 3.3 单测覆盖提示与偏离回退

## 4. 桌面端界面

- [ ] 4.1 增加“残局闯关”模式入口与关卡列表（按难度、显示最佳星级）
- [ ] 4.2 棋盘加载关卡 FEN，显示步数上限、提示、重来、返回按钮
- [ ] 4.3 过关/失败提示与星级结算
- [ ] 4.4 进度持久化到本地文件并启动时加载

## 5. Web 端

- [ ] 5.1 桥接暴露 `chessLoadPuzzles(text)`、`chessStartPuzzle(id)`、`chessHint()`、`chessPuzzleState()`
- [ ] 5.2 前端增加“残局”模式：关卡列表、步数、提示、重来、星级
- [ ] 5.3 进度保存到 `localStorage`

## 6. 验证

- [ ] 6.1 桌面端通关 1–2 关并验证星级与进度保存
- [ ] 6.2 Web 端通关同一关，刷新后进度仍在
- [ ] 6.3 `mvn test` 与 `mvn clean package` 通过，归档并合并 delta specs
