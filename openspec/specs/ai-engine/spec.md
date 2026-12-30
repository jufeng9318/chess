# ai-engine 规范（基线）

## Requirements

### Requirement: 单线程搜索
`core` 的 `ChessAI.getBestMove(board, color)` SHALL 为单线程实现：迭代加深 Alpha-Beta（Negamax）+ PVS + LMR + 置换表 + Killer/History + 静态搜索 + 期望窗口；软时限 6 秒、硬时限 8 秒；`maxDepth` 为 EASY=4、MEDIUM=6、HARD=10。

#### Scenario: 返回合法着法
- **WHEN** 调用 `getBestMove` 且局面存在合法着法
- **THEN** 返回值是 `MoveValidator.getAllLegalMoves(board, color)` 中的着法

#### Scenario: 超时中止
- **WHEN** 搜索耗时超过软时限
- **THEN** 停止继续加深，返回已完成深度的最佳着法

### Requirement: 搜索终局判定
`ChessAI.alphaBeta` SHALL 将无合法着法统一视为当前走子方失败，返回负的将杀分；不得把困毙（未被将军但无着法）评估为和棋 `0`。

#### Scenario: 困毙在搜索中为负
- **WHEN** 搜索节点中某一方无合法着法且未被将军
- **THEN** 该节点返回 `-(90000 + ply * 50)` 形式的负分，而不是 `0`

#### Scenario: 将杀分仍按层数区分
- **WHEN** 较浅层与较深层分别出现将杀
- **THEN** 负分绝对值随 `ply` 增大，优先选择更快的将杀

### Requirement: 开局库
`OpeningBook` SHALL 在搜索前按局面哈希查询内置开局着法，命中时优先返回（从前 1/3 高分变化中随机选择）。

#### Scenario: 初始局面命中开局库
- **WHEN** 初始局面红方走子
- **THEN** 返回开局库中的中炮/仙人指路等着法并打印 `[AI] Book move: ...`

### Requirement: 局面评估
`Evaluator` SHALL 返回红方视角分数，包含子力价值、位置加分表（PST）、王安全、过河兵与残局调整。

#### Scenario: 子力优势体现
- **WHEN** 红方多一枚车且无其他补偿
- **THEN** `evaluate(board)` 返回明显正值

### Requirement: 桌面并行搜索
`desktop` 的 `ParallelChessAI` SHALL 在 HARD 且可用核心数大于 1 时将根着法分组交给线程池并行搜索，合并各组结果后返回最佳着法；低难度或单核时回退到 `ChessAI` 单线程搜索。

#### Scenario: 并行结果合法
- **WHEN** HARD 难度调用 `ParallelChessAI.getBestMove`
- **THEN** 返回的着法合法且日志输出 `[AI] d=... n=... s=... t=...ms -> ...`

### Requirement: 外部 UCCI 引擎适配器
`ElephantEyeEngine` SHALL 实现 `ChessEngine`，通过 `ProcessBuilder` 启动外部 UCCI 引擎并支持 `toFen`、`getBestMove`、`shutdown`。

#### Scenario: 适配器可编译
- **WHEN** 构建 `desktop` 模块
- **THEN** `ElephantEyeEngine` 正常编译（当前未接入 UI 与难度选择）

### Requirement: CLI 工具
`EngineCLI` SHALL 支持 `ucci`、`setboard <FEN>`、`setside`、`go [depth N]`、`bench`、`quit` 命令。

#### Scenario: 基准测试
- **WHEN** 依次输入 `ucci`、`bench`、`quit`
- **THEN** 输出搜索节点数、耗时与最佳着法
