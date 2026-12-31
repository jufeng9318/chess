# Change: improve-ai-engine

## Why

代码审查发现多处 AI 缺陷，直接影响棋力与正确性：

- **Killer Move 失效**：`sortMoves` 用 `a == k[0]` 比较新建的 `Move` 对象，永远不相等，Killer 启发实际未生效。
- **静态搜索不合法**：`quiescence` 使用未过滤送将的 `getLegalMoves`，可能搜索到送将/吃将着法；被将军时不应直接 stand-pat。
- **搜索宽度硬截断**：`alphaBeta` 在 `depth>=4` 时只搜前 12 着，被将军时可能漏掉解将着法。
- **置换表将杀分未按 ply 调整**：不同层数复用将杀分会失真。
- **难度配置分裂**：`Difficulty.depth` 为 2/4/6 且未被使用，`ChessAI` 构造器硬编码 4/6/10。
- **性能偏低**：`isCheck` 通过枚举敌方全部着法判断攻击，`Evaluator` 每局多次调用；`getAllLegalMoves` 每步 execute/undo；Web 单线程 6 秒/步体验差。
- **开局库风险**：哈希为简单乘加异或且命中后不校验着法合法性，冲突时可能返回非法着法导致 AI 直接判负。

## What Changes

- 修复 Killer 比较（改用 `Move.equals` 或坐标比较），补充排序单测。
- 重写 `quiescence`：只使用过滤后的合法吃子着法；被将军时搜索全部合法解将着法且不做 stand-pat。
- `alphaBeta`：被将军时不应用 12 着宽度限制并做将棋延伸（可选）；修正置换表将杀分 ply 调整与边界返回值。
- 难度配置集中到 `Difficulty`：每个难度定义最大深度、软/硬时限、随机/漏着策略；EASY 增加拟人化失误，MEDIUM/HARD 保持强度；Web 与桌面共用同一配置。
- `isCheck` 改为直接攻击检测（车/炮/马/兵/将帅对面），`Evaluator` 复用单次检测结果；`filterMovesCausingOwnCheck` 与搜索性能随之提升。
- 开局库改为 Zobrist 哈希（或强哈希）+ 返回前校验着法合法性，并扩充常见开局变化。
- 资源控制：并行搜索子实例的置换表大小可配置并限制总内存；按难度设置时间预算（Web 单线程更短）。
- 用 `EngineCLI bench` 建立修复前后基准，增加 AI 自对弈冒烟测试（不出现非法着法/异常/无限循环）。

## Impact

- 能力：`ai-engine`（`core/.../ai/*`、`desktop/.../engine/ParallelChessAI.java`、`cli/.../EngineCLI.java`）
- 行为：AI 着法与耗时可能变化；`Difficulty` 配置成为唯一来源；Web 端思考时间按难度缩短
- 依赖：M1（规则修复与测试基建）；建议在 M2 完成后联调 Web 端时间预算
