## ADDED Requirements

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
