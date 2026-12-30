## MODIFIED Requirements

### Requirement: 单线程搜索
`core` 的 `ChessAI.getBestMove(board, color)` SHALL 为单线程实现：迭代加深 Alpha-Beta（Negamax）+ PVS + LMR + 置换表 + Killer/History + 静态搜索 + 期望窗口；搜索 SHALL 使用 `Difficulty` 配置的深度与时限（默认软时限 6 秒、硬时限 8 秒）；被将军时 SHALL 搜索全部合法解将着法且不应用宽度截断；静态搜索 SHALL 只考虑过滤送将后的合法着法；Killer 排序 SHALL 按着法坐标/类型匹配而非对象引用。

#### Scenario: 返回合法着法
- **WHEN** 调用 `getBestMove` 且局面存在合法着法
- **THEN** 返回值是 `MoveValidator.getAllLegalMoves(board, color)` 中的着法

#### Scenario: 超时中止
- **WHEN** 搜索耗时超过配置的软时限
- **THEN** 停止继续加深，返回已完成深度的最佳着法

#### Scenario: Killer 生效
- **WHEN** 某层记录了一个非吃子 Killer 着法
- **THEN** 下一节点排序时同坐标着法优先于普通非吃子着法

#### Scenario: 静态搜索不搜非法着法
- **WHEN** 静态搜索节点存在会导致己方被将军的吃子着法
- **THEN** 该着法不被搜索

#### Scenario: 被将军时的静态搜索
- **WHEN** 静态搜索入口当前方被将军
- **THEN** 不做 stand-pat 截断，搜索全部合法解将着法；无解将着法时返回负将杀分

### Requirement: 开局库
`OpeningBook` SHALL 使用 Zobrist（或强哈希）索引局面，命中后 SHALL 校验着法在当前局面合法再返回；非法或哈希冲突时 SHALL 返回 `null` 交由搜索处理。

#### Scenario: 初始局面命中开局库
- **WHEN** 初始局面红方走子
- **THEN** 返回开局库中的中炮/仙人指路等着法并打印 `[AI] Book move: ...`

#### Scenario: 非法库着法被拒绝
- **WHEN** 查到的候选着法在当前局面不合法
- **THEN** 返回 `null`，由搜索计算着法

### Requirement: 桌面并行搜索
`desktop` 的 `ParallelChessAI` SHALL 在 HARD 且可用核心数大于 1 时将根着法分组交给线程池并行搜索，合并各组结果后返回最佳着法；低难度或单核时回退到 `ChessAI` 单线程搜索；子实例置换表大小 SHALL 可配置以控制总内存。

#### Scenario: 并行结果合法
- **WHEN** HARD 难度调用 `ParallelChessAI.getBestMove`
- **THEN** 返回的着法合法且日志输出 `[AI] d=... n=... s=... t=...ms -> ...`

#### Scenario: 内存受控
- **WHEN** HARD 并行搜索启动多个子实例
- **THEN** 总置换表内存不超过配置预算

## ADDED Requirements

### Requirement: 难度分层
`Difficulty` SHALL 作为唯一配置来源，定义各难度的最大深度、软/硬时限与随机/失误策略；`ChessAI`、桌面端与 Web 端 SHALL 读取同一配置。

#### Scenario: 配置映射
- **WHEN** 以 EASY、MEDIUM、HARD 分别构造 `ChessAI`
- **THEN** 其最大深度与时限与 `Difficulty` 配置一致

#### Scenario: EASY 拟人失误
- **WHEN** EASY 难度在存在明显最优着的局面搜索
- **THEN** 按配置概率选择次优/候选着法，而非总是返回最优着

### Requirement: 将军检测性能
`MoveValidator.isCheck(board, color)` SHALL 通过从将帅位置反向扫描攻击源（车、炮、马、兵、将帅对面）直接判断是否被将军，而不枚举敌方全部着法，且结果与原有语义一致。

#### Scenario: 各兵种攻击检测
- **WHEN** 敌方车/炮/马/兵或将帅对面分别攻击己方将帅
- **THEN** `isCheck` 返回 `true`；无攻击时返回 `false`
