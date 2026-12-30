# Change: fix-xiangqi-rules

## Why

规则正确性是所有对弈模式（桌面、Web、残局、复盘）的基础。当前存在硬性规则错误与缺失：

- **将帅对面未被禁止**：`isKingsFacing` 只在 `Evaluator` 中使用，`MoveValidator.isCheck` 只检查敌方棋子能否走到将帅格，而将帅的 `getKingMoves` 只能走一步，检测不到对脸。实测红车离开中线暴露将帅对面时 `getAllLegalMoves` 仍允许，且 `isCheck` 返回 `false`。
- **困毙被判和棋**：`GameSession.checkGameOver` 在无合法着法且未被将军时调用 `onDraw()`；`ChessAI.alphaBeta` 同样返回 `0`。按中国象棋规则，困毙应判负。
- **缺少和棋/限着裁决**：没有三次重复、60 回合自然限着、长将判负；对局可能无限循环。
- **缺少认输与和棋操作**：界面只有新游戏/悔棋，README 却宣称支持“和棋/认输判定”。
- **没有单元测试**：上述错误无法被自动发现。

## What Changes

- 修正 `MoveValidator.isCheck`，将将帅对面纳入被将军判定，使合法性过滤自动禁止对脸着法。
- 困毙在 `GameSession` 与 `ChessAI` 搜索中统一判负。
- `GameSession` 增加局面历史、无吃子半回合计数，实现三次重复判和、60 回合自然限着判和、长将判负。
- 增加 `resign()` / `agreeDraw()` API，桌面端工具栏增加“认输 / 和棋”按钮。
- 引入 JUnit 5 与 `mvn test`，补齐棋子走法、将帅对面、困毙、重复/限着、初始局面着法计数回归测试。
- 修正 README 中与实现不符的规则描述。

## Impact

- 能力：`rules-engine`、`game-session`、`ai-engine`
- 代码：`core/.../model/MoveValidator.java`、`core/.../game/GameSession.java`、`core/.../ai/ChessAI.java`、`desktop/.../controller/GameController.java`、`desktop/.../view/GameView.java`、`core/pom.xml`、根 `pom.xml`
- 行为：非法对脸着法被拒绝；困毙由和棋改为胜负；新增认输/和棋/重复/限着结束方式；不影响现有正常走子与 AI 流程。
