# endgame-training 规范（基线）

## Requirements

### Requirement: 残局关卡库
系统 SHALL 提供残局关卡库，每关包含唯一 id、标题、出处、初始 FEN、玩家执方、玩家步数上限、解法着法序列、提示文本与难度；关卡数据 SHALL 能通过 `PuzzleCodec` 解析并在构建测试中校验解法正确性。

#### Scenario: 关卡数据校验
- **WHEN** 运行关卡校验测试
- **THEN** 每关按解法序列执行后，对方无合法着法，且玩家步数不超过该关 `moveLimit`

#### Scenario: 解析非法数据
- **WHEN** 关卡文本缺少 `fen` 或 `solution` 字段
- **THEN** `PuzzleCodec.parse` 抛出 `IllegalArgumentException` 并指出关卡 id

### Requirement: 残局对局流程
系统 SHALL 允许从任意关卡开局：加载该关 FEN 与玩家执方，玩家执黑时 AI 先行；玩家步数达到上限且未将死对方时判闯关失败；对方无合法着法时判闯关成功。

#### Scenario: 红先胜过关
- **WHEN** 玩家按正确解法在步数上限内将死对方
- **THEN** 提示闯关成功并结算星级

#### Scenario: 步数耗尽失败
- **WHEN** 玩家走满 `moveLimit` 步且对局未结束
- **THEN** 对局结束并提示闯关失败，可重来

#### Scenario: 重来
- **WHEN** 玩家点击重来
- **THEN** 棋盘恢复关卡初始局面，步数与提示次数清零

### Requirement: 提示
系统 SHALL 在残局模式提供提示：当玩家尚未偏离内置解法时提示解法下一着；已偏离时使用引擎推荐着法；提示次数影响星级。

#### Scenario: 按解法提示
- **WHEN** 玩家尚未走子且点击提示
- **THEN** 高亮解法第一步的起点与终点，提示次数 +1

#### Scenario: 偏离后提示
- **WHEN** 玩家走出与解法不同的着法后点击提示
- **THEN** 由引擎给出当前局面的推荐着法并高亮

### Requirement: 星级与进度
系统 SHALL 记录每关的最佳星级与是否通关，并在桌面端与 Web 端分别持久化；星级规则为：未使用提示且步数不超限通关 3 星，使用 1 次提示 2 星，其余通关 1 星。

#### Scenario: 三星通关
- **WHEN** 玩家不使用提示并在步数上限内通关
- **THEN** 该关记录为 3 星

#### Scenario: 进度持久化
- **WHEN** 通关后关闭并重新打开应用
- **THEN** 关卡列表仍显示已通关与最佳星级
