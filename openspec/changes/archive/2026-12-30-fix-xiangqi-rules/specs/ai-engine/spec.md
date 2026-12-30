## ADDED Requirements

### Requirement: 搜索终局判定
`ChessAI.alphaBeta` SHALL 将无合法着法统一视为当前走子方失败，返回负的将杀分；不得把困毙（未被将军但无着法）评估为和棋 `0`。

#### Scenario: 困毙在搜索中为负
- **WHEN** 搜索节点中某一方无合法着法且未被将军
- **THEN** 该节点返回 `-(90000 + ply * 50)` 形式的负分，而不是 `0`

#### Scenario: 将杀分仍按层数区分
- **WHEN** 较浅层与较深层分别出现将杀
- **THEN** 负分绝对值随 `ply` 增大，优先选择更快的将杀
