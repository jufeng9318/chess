# Design: fix-xiangqi-rules

## 技术方案

### 1. 将帅对面纳入将军判定

在 `MoveValidator.isCheck(Board board, Color color)` 中，找到己方将帅后、遍历敌方棋子前加入：

```java
if (isKingsFacing(board)) return true;
```

`filterMovesCausingOwnCheck` 已经通过 `isCheck` 过滤着法，因此无需改动调用方；`getAllLegalMoves` 与 `GameSession` 选子逻辑自动生效。`isKingsFacing` 的现有实现已正确处理“同列且中间无子”，保持不变。

### 2. 困毙判负

- `GameSession.checkGameOver()`：`enemyMoves.isEmpty()` 时不再区分 `isCheck`，一律 `onGameOver(currentTurn)`；删除 `onDraw()` 及 `和棋！` 文案（和棋改由重复/限着/双方同意产生）。
- `ChessAI.alphaBeta()`：`moves.isEmpty()` 一律返回 `-(90000 + ply * 50)`，不再返回 `0`。
- 注意：`quiescence` 不生成全量着法，不参与终局判定，保持现状。

### 3. 重复局面、自然限着与长将

在 `GameSession` 中维护：

- `List<Long> positionHistory`：每步走子后记录“局面 + 轮走方”的签名（首次记录开局局面）。
- `int halfMoveClock`：无吃子半回合计数，吃子或兵/卒前进时清零（简化：吃子清零即可满足 60 回合自然限着语义）。
- 判定顺序（每次走子后、终局检查后执行）：
  1. **长将判负**：若同一局面签名出现第 3 次，检查该局面首次出现到最后一次之间是否每一步都由同一方将军（走子后 `isCheck(对方)` 为真）；若是，判该方负，消息 `长将判负！`。
  2. **三次重复判和**：同一签名出现第 3 次且不构成上述长将，判和，消息 `三次重复局面，和棋！`。
  3. **60 回合自然限着**：`halfMoveClock >= 120`，判和，消息 `60 回合自然限着，和棋！`。

局面签名使用 `Board` 上的棋子布局 + 轮走方，在 `core/.../game/PositionKey.java` 中实现（可复用 `ChessAI` 的 Zobrist 思路或简单 64 位滚动哈希；不要求与 `ChessAI` 置换表一致）。悔棋与重开时同步回退/清空历史与计数。

### 4. 认输与和棋 API

- `GameSession.resign()`：仅玩家回合且未结束时有效，`state=GAME_OVER`，`listener.onGameOver("你已认输，AI 获胜！")`，`notifyStatus("游戏结束")`。
- `GameSession.agreeDraw()`：仅玩家回合且未结束时有效，判和，消息 `双方同意和棋！`。
- `GameController` 暴露 `resign()` / `agreeDraw()`；`GameView` 工具栏增加“认输 / 和棋”按钮，点击前弹确认框（可选），`GAME_OVER` 时按钮禁用或点击无操作。

### 5. 测试策略

- 根 `pom.xml` 增加 JUnit 5（`junit-jupiter`）与 `maven-surefire-plugin`；`core` 添加测试依赖。
- `MoveValidatorTest`：构造局面（`Board.set`）验证蹩马腿、塞象眼、炮翻山、兵过河、将帅对面、牵制送将。
- `GameSessionTest`：使用记录型 `AiRunner`（保存回调由测试触发）验证选子、落子、AI 回合、悔棋、重开、困毙、重复、限着、长将、认输、和棋。
- `PerftTest`：从标准开局统计深度 1–2（必要时 3）的合法着法数并固化快照，作为规则回归基准。

## 风险与取舍

- 长将判定只覆盖“连续将军导致重复”的简化规则；长捉、一将一杀等复杂裁决不在 M1 范围，后续可在 `game-session` 规范中扩展。
- 60 回合自然限着按“无吃子半回合达到 120”实现，不额外校验将军着法；与正式规则可能有细微差异，测试中固化当前约定。
- 困毙改判负会影响 AI 搜索中的和棋判断（原本无着法返回 0），属于预期修正。
