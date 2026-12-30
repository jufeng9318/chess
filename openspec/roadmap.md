# 开发路线图（OpenSpec）

按“先正确、再可玩、再增强”的顺序推进。每个变更独立一个 `changes/<id>/` 目录，完成后按 OpenSpec 流程归档并更新 `openspec/specs/`。

| 里程碑 | 变更 ID | 优先级 | 依赖 | 目标结果 |
|---|---|---|---|---|
| M1 规则正确性与测试 | [`fix-xiangqi-rules`](changes/fix-xiangqi-rules/proposal.md) | P0 | 无 | 将帅对面禁止、困毙判负、重复/60 回合/长将判定、认输与和棋、JUnit 5 规则与回归测试 |
| M2 完成 Web 端 | [`complete-web-client`](changes/complete-web-client/proposal.md) | P0 | M1（认输/和棋接口） | Canvas 棋盘与棋子、完整交互、Web Worker AI、状态/将军/结束提示、响应式与 PWA |
| M3 棋谱与复盘 | [`add-game-record-review`](changes/add-game-record-review/proposal.md) | P1 | M1、M2 | 中文记谱着法列表、FEN 导入导出、保存/加载、复盘浏览、AI 分析与外部引擎接入 |
| M4 残局闯关 | [`add-endgame-puzzles`](changes/add-endgame-puzzles/proposal.md) | P1 | M1、M2 | 经典残局关卡、提示、步数限制、星级与进度保存 |
| M5 AI 增强 | [`improve-ai-engine`](changes/improve-ai-engine/proposal.md) | P1 | M1 | 修复 killer/quiescence/搜索宽度、开局库校验与扩充、难度分层、性能与时间管理 |
| M6 工程卫生与 CI | [`chore-ci-repo-hygiene`](changes/chore-ci-repo-hygiene/proposal.md) | P2 | M1 | GitHub Actions 跑 `mvn test` 与 web 构建、清理入库二进制、文档与提交规范同步 |

## 建议执行顺序

1. **M1**：规则正确性是所有模式（人机、Web、残局、复盘）的地基，先修并补测试。
2. **M2**：让网页端真正可下完整一局；桌面端与 Web 端共用 `GameSession`。
3. **M5** 可与 M2 并行：AI 修复独立于界面，先修 killer/quiescence 能明显提升棋力与速度。
4. **M3**：棋谱、FEN、复盘是单机+网页的核心留存功能。
5. **M4**：残局闯关与提示，形成训练闭环。
6. **M6**：把测试与构建固化到 CI，并清理仓库。

## 协作约定

- 每个变更实施前先审阅 `proposal.md`、`design.md` 与 `specs/` 增量；实施时按 `tasks.md` 勾选。
- 变更完成后：把 delta specs 合并进 `openspec/specs/`，将变更目录移入 `openspec/changes/archive/<日期>-<id>/`。
- 每次变更的验收以对应 `specs/` 中的 Scenario 和 `tasks.md` 全部勾选为准。
