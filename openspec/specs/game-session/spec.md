# game-session 规范（基线）

## Requirements

### Requirement: 玩家选子与落子
`GameSession.onCellClick(row, col)` SHALL 在玩家回合处理选子、换选、取消选子与落子，并通过 `GameListener` 通知选中棋子与合法落点。

#### Scenario: 选中己方棋子
- **WHEN** 玩家回合点击己方棋子
- **THEN** 触发 `onSelectionChanged(selected, validMoves)`，`validMoves` 仅包含过滤送将后的合法着法

#### Scenario: 落子后切换回合
- **WHEN** 玩家点击合法落点
- **THEN** 着法执行、加入历史、触发 `onBoardChanged`，随后进入 AI 回合

### Requirement: AI 回合调度
`GameSession` SHALL 通过 `AiRunner.requestMove(boardCopy, color, difficulty, callback)` 异步请求 AI，状态置为 `AI_THINKING`；回调必须回到 UI 线程；重开或过期请求的结果 SHALL 被忽略。

#### Scenario: 正常 AI 应招
- **WHEN** AI 回调返回合法着法
- **THEN** `applyAiMove` 执行着法、通知棋盘变化、回合切回玩家并通知状态 `红方回合`

#### Scenario: 重开后忽略过期结果
- **WHEN** AI 思考期间调用 `restart`
- **THEN** 调用 `aiRunner.cancel()`，旧回调因 `aiGeneration` 不匹配被丢弃

### Requirement: 悔棋
`GameSession.undoMove()` SHALL 在玩家回合撤销 AI 与玩家各一步，回到玩家走子前；AI 思考中或游戏结束时 SHALL 不执行。

#### Scenario: 撤销一轮
- **WHEN** 玩家走子、AI 应招后在玩家回合点击悔棋
- **THEN** 两步均被撤销，棋盘恢复，状态回到 `红方回合`

### Requirement: 重开与难度
`GameSession.restart(difficulty)` SHALL 取消 AI、重置棋盘与历史、清空选中并通知棋盘/选中/状态变化。

#### Scenario: 新游戏
- **WHEN** 调用 `restart(Difficulty.HARD)`
- **THEN** 棋盘回到标准开局，`state=PLAYER_TURN`，`turn=RED`，状态文案为 `红方回合`

### Requirement: 对局结束判定
`GameSession` SHALL 在每次走子后检查对方是否还有合法着法；无合法着法时结束对局并触发 `onGameOver(message)`，状态置为 `GAME_OVER` 并通知状态 `游戏结束`。

#### Scenario: 将死
- **WHEN** 一方被将军且无合法着法
- **THEN** 胜方为当前走子方，触发 `onGameOver`

#### Scenario: 困毙（当前实现，待 M1 修正）
- **WHEN** 一方无合法着法但未被将军
- **THEN** 当前实现调用 `onDraw()` 提示 `和棋！`
