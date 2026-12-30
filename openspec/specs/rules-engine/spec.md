# rules-engine 规范（基线）

## Requirements

### Requirement: 棋盘与棋子初始化
`Board` SHALL 提供 10×9 网格，`init()` SHALL 按标准开局摆放红黑双方 32 枚棋子（红方在下、黑方在上）。

#### Scenario: 标准开局
- **WHEN** 调用 `new Board()` 并执行 `init()`
- **THEN** 棋盘上共有 32 枚棋子，红帅位于 `(9,4)`，黑将位于 `(0,4)`，红方先行

### Requirement: 棋子基本走法
`MoveValidator` SHALL 为每种棋子生成符合规则的候选着法：将/帅仅限九宫内一步直行；士/仕九宫内一步斜行；象/相走田且不过河、塞象眼不可行；马走日且蹩马腿不可行；车直线通行；炮走直线、隔一子吃子；兵/卒过河前只能前进、过河后可横走。

#### Scenario: 蹩马腿
- **WHEN** 马的行进方向紧邻格有任意棋子
- **THEN** 该方向的马步着法不生成

#### Scenario: 炮翻山吃子
- **WHEN** 炮与目标敌方棋子之间恰好隔一枚棋子
- **THEN** 生成吃子着法；中间无棋子或隔两枚以上棋子时不可吃

#### Scenario: 兵过河横走
- **WHEN** 红兵位于 `row <= 4`（已过河）
- **THEN** 除向前外还生成左右横走着法

### Requirement: 着法执行与撤销
`Move` SHALL 支持 `execute(board)` 与 `undo(board)`，执行时记录被吃棋子，撤销时恢复棋盘与棋子坐标。

#### Scenario: 吃子后撤销
- **WHEN** 执行一步吃子着法后再调用 `undo`
- **THEN** 移动棋子回到起点，被吃棋子回到目标格，双方 `row/col` 与执行前一致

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

#### Scenario: 将死判定
- **WHEN** 一方被将军且 `getAllLegalMoves` 为空
- **THEN** `isCheck` 返回 `true`，该方无合法着法
