# Tasks: improve-ai-engine

## 1. 搜索正确性

- [x] 1.1 修复 `sortMoves` / `recordKiller` 的 Move 比较（改用 `equals`），补充排序单测
- [x] 1.2 重写 `quiescence`：仅搜索过滤后的合法着法；被将军时搜索全部解将着法且不做 stand-pat；统一 Negamax 视角
- [x] 1.3 `alphaBeta`：被将军时不应用 12 着宽度限制；调整宽度策略
- [x] 1.4 修正置换表将杀分 ply 调整与探测返回值
- [x] 1.5 单测覆盖：killer 排序、quiescence 不产生送将着法、被将军解将、TT 将杀分

## 2. 性能优化

- [x] 2.1 `MoveValidator.isCheck` 改为直接攻击检测（车/炮/马/兵/将帅对面）
- [x] 2.2 补充 `isCheck` 单测覆盖各攻击方式，确保与原语义一致
- [x] 2.3 `Evaluator` 合并重复 `isCheck` 调用
- [x] 2.4 用 `EngineCLI bench` 记录修复前后节点数/耗时对比
- [x] 2.5 视基准结果优化 `getAllLegalMoves` 的合法性检查开销

## 3. 难度配置

- [x] 3.1 将最大深度、软/硬时限、随机/漏着策略集中到 `Difficulty`
- [x] 3.2 `ChessAI` 构造器改为读取 `Difficulty` 配置，移除硬编码 4/6/10
- [x] 3.3 EASY 实现受控失误（候选随机/次优着），MEDIUM/HARD 保持强度
- [x] 3.4 Web 端使用同一配置（按难度缩短时限）
- [x] 3.5 单测验证难度配置映射与 EASY 随机行为（固定种子）

## 4. 开局库

- [x] 4.1 开局库改用 Zobrist/强哈希，并在返回前校验着法合法
- [x] 4.2 扩充常见开局变化到数百条
- [x] 4.3 单测：库内着法合法、非法/冲突返回 null

## 5. 并行与资源

- [x] 5.1 并行子实例置换表大小可配置，总内存控制在预算内
- [x] 5.2 软/硬时限由配置注入，日志格式保持 `[AI] d= n= s= t= ->`
- [x] 5.3 验证 HARD 并行与 Web 单线程在时限内返回

## 6. 验证

- [x] 6.1 `mvn test` 全绿
- [x] 6.2 AI 自对弈冒烟测试（各难度若干局）：无非法着法、无异常、无死循环
- [x] 6.3 `EngineCLI bench` 前后对比记录在变更说明中
- [x] 6.4 桌面端与 Web 端 HARD 对局体验验证，归档并合并 delta specs
