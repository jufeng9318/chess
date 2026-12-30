# Tasks: add-game-record-review

## 1. core：记谱与棋谱模型

- [ ] 1.1 新增 `ChineseNotation.describe(Board before, Move move)`，覆盖红黑列号、进/退/平、前/后/中
- [ ] 1.2 新增 `ChineseNotationTest`（炮二平五、马8进7、车一进一、前兵进一、士六进五等）
- [ ] 1.3 新增 `GameRecord` / `MoveRecord` 与 JSON 序列化/反序列化（不引入第三方库）
- [ ] 1.4 新增 `GameRecordTest`（往返、非法着法/非法 FEN 拒绝）
- [ ] 1.5 `GameSession` 暴露 `getMoveHistory()`、`exportRecord()`、`loadRecord(GameRecord)` 与 `jumpToPly` 所需数据

## 2. 桌面端：棋谱与复盘

- [ ] 2.1 右侧着法列表面板（中文记谱 + 回合编号），当前步高亮
- [ ] 2.2 复盘导航：首步/上一步/下一步/末步，点击列表跳转，只读渲染
- [ ] 2.3 FEN 导入/导出对话框，校验非法 FEN
- [ ] 2.4 棋谱保存/打开（`.xq.json`），最近一局自动保存
- [ ] 2.5 对局结束后自动进入复盘状态，“返回对局”禁用

## 3. 分析模式

- [ ] 3.1 core 提供分析辅助：给定局面返回最佳着法与分数（浅层/时限），供桌面与 Web 复用
- [ ] 3.2 桌面端后台分析：逐步评分、评估条、失误/严重失误标记
- [ ] 3.3 分析进度与取消（新局/关闭时停止）
- [ ] 3.4 单测覆盖评分差阈值分类

## 4. 外部引擎接入

- [ ] 4.1 `ElephantEyeEngine` 增加可配置路径与启动失败回退
- [ ] 4.2 桌面端设置入口：启用外部引擎、选择引擎文件、测试连接
- [ ] 4.3 分析优先使用外部引擎；最高难度可选外部引擎；失败回退内置
- [ ] 4.4 验证 Pikafish/ElephantEye 至少一个引擎可完成 `position fen` + `go` 流程（无引擎时跳过并记录）

## 5. Web 端

- [ ] 5.1 着法列表与复盘跳转
- [ ] 5.2 FEN 导入/导出（文本框 + 文件）
- [ ] 5.3 `localStorage` 保存/加载最近对局
- [ ] 5.4 Worker 分析（复用 `chessFindBestMove` 思路，支持评分返回）

## 6. 验证

- [ ] 6.1 桌面端：走若干步→保存→重开→打开棋谱→逐步复盘→查看分析标记
- [ ] 6.2 Web 端：同样流程验证，刷新后最近对局仍在
- [ ] 6.3 `mvn test` 与 `mvn clean package` 通过，归档并合并 delta specs
