## MODIFIED Requirements

### Requirement: 对局结束判定
`GameSession` SHALL 在每次走子后检查对方是否还有合法着法；无合法着法时结束对局并触发 `onGameOver(message)`，状态置为 `GAME_OVER` 并通知状态 `游戏结束`；被将军或无子可走（困毙）均判当前走子方胜。

#### Scenario: 将死
- **WHEN** 一方被将军且无合法着法
- **THEN** 胜方为当前走子方，触发 `onGameOver`

#### Scenario: 困毙判负
- **WHEN** 一方无合法着法但未被将军
- **THEN** 当前走子方胜，触发 `onGameOver`，不再提示和棋

## ADDED Requirements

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
