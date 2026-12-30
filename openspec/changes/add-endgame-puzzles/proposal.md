# Change: add-endgame-puzzles

## Why

残局闯关是单机象棋最直接的训练场景，也是竞品（天天象棋“残局闯关/题库训练”、Xiangqi.com“Puzzles”）的核心留存功能。当前项目只能从标准开局对弈，缺少短时练习、提示与进度反馈。

## What Changes

- `core` 新增：
  - `GameSession` 支持自定义初始局面（FEN）、玩家执方与玩家步数上限（执黑时 AI 先行）。
  - 残局数据模型与解析：`Puzzle`（id、标题、出处、FEN、玩家执方、步数限制、解法着法、提示文本、难度）、`PuzzleCodec`（行式文本格式，避免引入 JSON 解析器，兼容 TeaVM）。
  - 提示逻辑：玩家着法与内置解法前缀一致时给出下一着；偏离后回退到 `ChessAI` 推荐着法。
- 新增残局关卡库（首批 10–20 关经典杀法，含 FEN、解法、提示、步数限制），并配套校验测试。
- 桌面端新增“残局闯关”界面：关卡列表、步数/星级显示、提示按钮、重来、自动判定过关/失败、进度保存。
- Web 端新增残局模式页面/面板：加载同一份关卡文本，进度存 `localStorage`。
- 进度与星级：无提示且步数不超限通关 3 星，使用 1 次提示 2 星，其余通关 1 星；记录已通关关卡与最佳星级。

## Impact

- 能力：`endgame-training`（新增）、`game-session`、`web-client`
- 代码：`core/.../game/GameSession.java`、`core/.../game/puzzle/{Puzzle,PuzzleCodec,PuzzleLibrary}.java`、`core/src/main/resources/puzzles/classic.txt`、`desktop/.../view/*`、`desktop/.../controller/*`、`web/.../ChessWebBridge.java` 与前端
- 依赖：M1（规则与测试）、M2（Web 界面与桥接）
