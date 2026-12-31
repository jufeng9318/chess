# Change: add-game-record-review

## Why

单机象棋的长期价值在于“下完能回看、能保存、能分析”。当前既没有着法列表与中文记谱，也不能导入导出 FEN、保存对局或复盘；桌面端 `ElephantEyeEngine` 虽已实现但从未接入界面。竞品（天天象棋、Xiangqi.com）都把棋谱、复盘和 AI 分析作为核心能力。

## What Changes

- `core` 新增：
  - 中文记谱生成器（`ChineseNotation`）：根据走子前后的棋盘生成“炮二平五 / 马8进7 / 前兵进一”等记谱。
  - 棋谱模型与序列化（`GameRecord`）：`initialFen`、着法列表（坐标 + 记谱）、难度、结果、时间戳；JSON 读写。
  - `GameSession` 暴露历史查询与载入能力：`getMoveHistory()`、`loadRecord(GameRecord)`、`exportRecord()`；支持按步数回放局面（复盘只读视图）。
- 桌面端：
  - 右侧着法列表面板，点击任意一步跳转复盘，支持首步/上一步/下一步/末步。
  - FEN 导入/导出对话框；棋谱保存/打开（文件）；最近对局本地保存。
  - AI 分析模式：逐步评估分、评估条、明显失误标记（分数骤降）。
  - 将 `ElephantEyeEngine` 接入设置：可选外部 UCCI 引擎（如 Pikafish）作为分析/最高难度引擎，不可用时回退内置引擎。
- Web 端：着法列表、复盘跳转、FEN 导入导出、`localStorage` 保存最近对局、Worker 分析。

## Impact

- 能力：`game-record`（新增）、`game-session`、`ai-engine`、`web-client`
- 代码：`core/.../game/ChineseNotation.java`、`core/.../game/GameRecord.java`、`core/.../game/GameSession.java`、`desktop/.../view/*`、`desktop/.../controller/GameController.java`、`desktop/.../engine/ElephantEyeEngine.java`、`web/.../ChessWebBridge.java` 与前端
- 依赖：M1（规则与测试基建）、M2（FEN 编解码与 Web 界面）
