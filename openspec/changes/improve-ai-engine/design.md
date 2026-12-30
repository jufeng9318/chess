# Design: improve-ai-engine

## 搜索正确性

### Killer 比较

`sortMoves` 中把 `a == k[0]` 改为 `a.equals(k[0])`（`Move.equals` 已比较起止坐标与棋子类型/颜色），`recordKiller` 同理用 `!move.equals(killers[ply][0])`。补充单测：同一层记录 killer 后，新生成的同坐标着法应排在普通着法前。

### Quiescence

- 生成着法时使用 `MoveValidator.filterMovesCausingOwnCheck(board, caps)`（或先判断己方是否被将军，被将军时取全部合法着法）。
- 若 `MoveValidator.isCheck(board, color)`：
  - 不做 stand-pat 截断；
  - 搜索所有合法着法（不只是吃子）；
  - 无合法着法返回负将杀分。
- 否则只搜索合法吃子着法，stand-pat 使用当前方视角分数（`color == RED ? eval : -eval`，修正现有正负号混用写法，统一为 Negamax 视角）。

### Alpha-Beta

- `moves.isEmpty()` 统一返回 `-(90000 + ply * 50)`（M1 已做困毙修正）。
- 被将军时不应用 `searchLimit = 12`，并保证解将着法排在前面；非被将军时可将宽度限制放宽（如 24）或仅对非吃子着法限宽。
- 置换表：存储时将将杀分转换为相对 ply 的形式（`score > MATE_THRESHOLD` 加/减 ply），探测时还原；`ttProbe` 命中时返回存储分数而非 `alpha/beta` 近似（按 TT 类型处理边界）。
- 迭代加深保持现状，增加节点计数与 seldepth 日志便于基准对比。

## 性能

### isCheck 直接攻击检测

不再遍历敌方所有棋子生成全部着法，改为从将帅位置反向扫描：

- 同列/同行：遇到第一个棋子判断是否敌方车；继续找第二个棋子判断是否敌方炮。
- 马：检查 8 个可能马位及对应马腿。
- 兵/卒：检查将帅前方与左右（过河后）的敌方兵。
- 将帅对面：同列无子直接返回 true。
- 士/象无需检测（不能攻击九宫外/过河）。

保持 `isCheck` 语义与现有测试一致；补充针对性单测（车/炮/马/兵/将帅对面）。

### 其它优化

- `Evaluator` 中把多次 `isCheck` 合并为每方一次并复用。
- `getAllLegalMoves` 在搜索中可先做轻量合法性判断，减少 execute/undo 次数（可选，视基准结果）。
- 基准：`EngineCLI bench` 固定局面、固定深度，记录节点数与耗时；目标在同等时间下节点数明显提升（记录前后对比数据，不设硬性数字门槛）。

## 难度分层

`Difficulty` 成为唯一配置来源，例如：

| 难度 | maxDepth | 软时限（桌面/Web） | 行为 |
|---|---|---|---|
| EASY | 2–4 | 1s / 0.5s | 以一定概率从候选着法中随机选择或走次优着，模拟新手失误 |
| MEDIUM | 6 | 3s / 2s | 正常搜索，少量随机性 |
| HARD | 10 | 6s / 6s | 全强度搜索，桌面并行 |

- 删除 `ChessAI` 中硬编码的深度表，改为读取 `Difficulty` 配置；Web 桥接与桌面端共用。
- 单测验证各难度深度/时限配置映射正确，EASY 在必胜局面不总是选择最优着（统计测试或注入随机种子）。

## 开局库

- 改用 Zobrist（或带完整局面校验的 64 位哈希）：命中后校验目标着法在当前局面合法（`MoveValidator` 过滤后存在），否则回退搜索。
- 扩充常见开局（中炮、屏风马、仙人指路、飞相局、过宫炮等）到数百条着法；保持按分数排序 + 前 1/3 随机。
- 单测：库内所有着法在对应局面合法；非法/冲突返回 null。

## 并行与资源

- `ParallelChessAI` 子实例置换表大小可配置（如 `TT_SIZE = 1 << 18`），总内存控制在合理范围（例如 HARD 并行 ≤ 64MB）。
- 搜索时间预算由 `Difficulty` 提供，`ChessAI` 构造时注入；`timeOut()` 使用配置的软时限，硬时限用于兜底。
- 日志保留 `[AI] d=... n=... s=... t=...ms -> ...` 格式，便于基准脚本解析。

## 验证

- 单元测试：Killer 排序、quiescence 合法性、被将军解将、TT 将杀分、`isCheck` 各攻击方式、难度配置、开局库合法性。
- 回归：`EngineCLI bench` 修复前后对比；AI 自对弈 10 局（EASY/MEDIUM/HARD 各若干）无非法着法、无异常、无死循环。
- Web：Worker 中 HARD 搜索不阻塞界面，重开可丢弃过期结果。
