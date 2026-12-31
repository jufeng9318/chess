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
`GameSession` SHALL 在每次走子后检查对方是否还有合法着法；无合法着法时结束对局并触发 `onGameOver(message)`，状态置为 `GAME_OVER` 并通知状态 `游戏结束`；被将军或无子可走（困毙）均判当前走子方胜。

#### Scenario: 将死
- **WHEN** 一方被将军且无合法着法
- **THEN** 胜方为当前走子方，触发 `onGameOver`

#### Scenario: 困毙判负
- **WHEN** 一方无合法着法但未被将军
- **THEN** 当前走子方胜，触发 `onGameOver`，不再提示和棋

### Requirement: 重复局面与自然限着
`GameSession` SHALL 记录每步走子后的局面（含轮走方）与无吃子半回合数，并在以下情形结束对局：同一局面第三次出现、连续 60 回合（120 半回合）无吃子、重复周期内同一方每步都将军（长将）。

#### Scenario: 三次重复判和
- **WHEN** 同一局面（含轮走方）第三次出现且不构成单方长将
- **THEN** 对局结束，消息为 `三次重复局面，和棋！`，状态为 `GAME_OVER`

#### Scenario: 60 回合自然限着
- **WHEN** 连续 120 个半回合没有吃子
- **THEN** 对局结束，消息为 `60 回合自然限着，和棋！`

#### Scenario: 长将判负
- **WHEN** 同一局面第三次出现，且重复区间内每一步都由同一方将军
- **THEN** 该方判负，消息为 `长将判负！`

#### Scenario: 悔棋回退计数
- **WHEN** 玩家在重复/限着判定前悔棋
- **THEN** 局面历史与无吃子计数回退到悔棋后的状态，不提前触发裁决

### Requirement: 认输与和棋
`GameSession` SHALL 提供 `resign()`（玩家认输，AI 胜）与 `agreeDraw()`（休闲单机直接判和）；仅在玩家回合且未结束时生效，否则忽略。

#### Scenario: 玩家认输
- **WHEN** 玩家回合调用 `resign()`
- **THEN** 状态变为 `GAME_OVER`，触发 `onGameOver("你已认输，AI 获胜！")`

#### Scenario: 双方和棋
- **WHEN** 玩家回合调用 `agreeDraw()`
- **THEN** 状态变为 `GAME_OVER`，触发 `onGameOver("双方同意和棋！")`

### Requirement: 自定义初始局面与玩家执方
`GameSession` SHALL 支持从指定 FEN 局面开局、指定玩家执方与玩家步数上限；玩家执黑时 AI 执红并先行；原标准开局构造方式保持兼容。

#### Scenario: 执黑时 AI 先行
- **WHEN** 以 `playerColor=BLACK` 从某 FEN 开局
- **THEN** 状态进入 `AI_THINKING`，AI 执红完成第一步后回到玩家回合

#### Scenario: 步数上限触发失败
- **WHEN** 玩家走子后达到 `playerMoveLimit` 且对方仍有合法着法
- **THEN** 对局结束并触发 `onGameOver`，状态为 `GAME_OVER`

#### Scenario: 默认构造行为不变
- **WHEN** 使用原构造器 `new GameSession(aiRunner, difficulty)`
- **THEN** 从标准开局开始，玩家执红，无步数限制
