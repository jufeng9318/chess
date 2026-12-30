## MODIFIED Requirements

### Requirement: 将军检测与合法性过滤
`MoveValidator.isCheck(board, color)` SHALL 检测 `color` 方将帅是否被敌方棋子攻击，包括将帅同列且中间无子的“对面”情形；`getAllLegalMoves` / `filterMovesCausingOwnCheck` SHALL 过滤执行后己方将帅被将军（含将帅对面）的着法。

#### Scenario: 将帅对面视为被将军
- **WHEN** 红帅与黑将在同一列且中间没有任何棋子
- **THEN** `isCheck(board, RED)` 与 `isCheck(board, BLACK)` 均返回 `true`

#### Scenario: 禁止走出将帅对面
- **WHEN** 红车是红帅与黑将之间唯一的遮挡，红方试图将车移出该列
- **THEN** 该着法不出现在 `getAllLegalMoves(board, RED)` 中

#### Scenario: 被牵制的棋子不能送将
- **WHEN** 某着法执行后己方将帅会被敌方车/炮/马等攻击
- **THEN** 该着法不出现在 `getAllLegalMoves` 结果中
