# Design: add-game-record-review

## 数据模型

```java
public class GameRecord {
    public String version = "1";
    public String initialFen;        // 默认标准开局
    public List<MoveRecord> moves;   // 每步：fromRow/fromCol/toRow/toCol/notation/captured
    public String difficulty;        // EASY/MEDIUM/HARD/EXTERNAL
    public String result;            // RED_WIN / BLACK_WIN / DRAW / UNFINISHED
    public String createdAt;         // ISO-8601
}
```

- 文件格式：UTF-8 JSON，扩展名 `.xq.json`；桌面端用 `FileChooser` 读写，Web 端用 `<input type=file>` / 下载 Blob，同时自动保存最近一局到 `localStorage`。
- 载入校验：版本号、FEN 合法性、着法逐步在 `Board` 上执行验证，任一步非法则拒绝并提示。

## 中文记谱

在 `ChineseNotation` 中实现纯函数 `String describe(Board before, Move move)`：

- 红方列号从右到左 1–9（中文数字），黑方从左到右 1–9（阿拉伯数字）。
- 动作：同列移动用 `进/退`（步数按行差），横移用 `平`（目标列号）。
- 同列同兵种有多个时用 `前/后`（兵卒多子时按前中后顺序），其余用“棋子名 + 起始列 + 动作 + 目标列/步数”。
- 生成前先在 `Board` 上执行该着法再撤销（或直接使用 `Move` 的坐标与 `piece`），不修改外部状态。
- 单测覆盖：炮二平五、马8进7、车一进一、前兵进一、士六进五等典型着法。

## 复盘与历史

- `GameSession` 记录 `List<Move>` 已有 `moveHistory`；新增 `getHistorySnapshots()` 或在 `GameRecord` 中保存每步坐标，复盘时从 `initialFen` 重新执行到目标步数得到只读 `Board`。
- 复盘视图与实时对局分离：进入复盘时禁用走子与 AI 调度，提供“返回对局”；对局结束后自动进入可复盘状态。
- `jumpToPly(int ply)` 只影响复盘渲染，不修改实时 `GameSession` 的棋盘（或通过临时 `Board` 实现）。

## 分析

- 内部引擎：对每个局面调用 `ChessAI`（浅层，如深度 4–6 或 300ms 时限）得到最佳着法与分数；记录每步评估，计算与最佳着法的分差，分差超过阈值（如 150 分）标记为“失误”，超过 300 分标记为“严重失误”。
- 桌面端在后台线程执行、Web 端在 Worker 执行，结果按步缓存；进度显示“分析中 x/y”。
- 外部引擎：`ElephantEyeEngine` 增加配置（引擎路径、是否启用）；`EngineManager` 根据设置返回外部或内置 `ChessEngine`。分析优先使用外部引擎（若可用），对弈最高难度可选外部引擎。协议交互复用现有 UCCI 读写，注意超时与进程回收。
- 评估条：以 `evaluate` 分数或搜索分数映射到 [-1000, 1000] 的条形显示（仅 UI 呈现）。

## 风险与取舍

- 中文记谱的“前/后/中”在复杂同列多兵场景需要仔细处理，测试先行；极端局面（同列三兵以上）按前中后顺序生成并在文档注明。
- 外部引擎路径依赖用户本地文件，默认关闭；Web 端不提供外部引擎（无法启动进程）。
- 分析耗时较长，采用浅层/时限与缓存，避免阻塞界面。
