# Design: add-endgame-puzzles

## 关卡数据格式

为避免在 core 引入 JSON 解析器并兼容 TeaVM，采用行式文本（`core/src/main/resources/puzzles/classic.txt`），`#` 开头为注释，空行分隔关卡：

```text
id: 001
title: 双车错
source: 适情雅趣
fen: 4k4/4a4/4b4/9/9/9/9/9/2R1R4/4K4 w - - 0 1
player: RED
moveLimit: 3
solution: 7,2,0,2;0,4,1,4;7,4,0,4
hint: 先用双车封锁将门，再沉底将杀
```

- `fen` 复用 M2 的 `FenCodec`；`player` 为 `RED`/`BLACK`；`moveLimit` 为玩家最多可走步数（超过且未将死对方判失败）；`solution` 为坐标着法序列（红黑交替，从初始局面开始），用于提示与测试校验。
- `PuzzleCodec.parse(String text)` 解析为 `List<Puzzle>`；Web 端通过 `fetch('puzzles/classic.txt')` 获取文本后传给桥接 `chessLoadPuzzles(text)`；桌面端从 classpath 读取。

## GameSession 扩展

新增配置入口（保持原构造器兼容）：

- `startFrom(String fen, Color playerColor, Difficulty difficulty, int playerMoveLimit)`
- 玩家执黑时：初始化后 `currentTurn=RED`（AI 先行），自动触发 AI 思考；`undoMove` 对执黑场景按“撤销到玩家上一回合”处理，残局模式可禁用悔棋或改为“重来”。
- 步数限制：每次玩家走子后计数 +1；若未结束且计数达到上限，结束对局并触发 `onGameOver("步数已用完，闯关失败")`。
- 过关判定：沿用 `checkGameOver`——AI 方无合法着法即玩家胜（过关）；玩家无合法着法即失败。

## 提示与判定

- 维护 `solutionIndex`：记录玩家已按解法完成的步数；玩家每走一步，若与 `solution[solutionIndex]` 一致则递增，否则标记“已偏离”。
- 提示：未偏离时高亮 `solution[solutionIndex]` 的起点与终点；已偏离时调用 `ChessAI`（EASY/MEDIUM，短时限）给出推荐着法并高亮。
- 提示次数记录：每关使用提示次数影响星级（0 次 3 星，1 次 2 星，≥2 次 1 星）。

## UI 与进度

- 桌面端：主窗口增加“残局闯关”入口或模式切换；左侧关卡列表（按难度分组、显示最佳星级），棋盘复用 `BoardCanvas`，工具栏显示步数 `已走/上限`、提示、重来、返回；进度写入 `~/.xiangqi/puzzle-progress.properties`（id=stars,hints）。
- Web 端：顶部模式切换“对弈 / 残局”；关卡选择列表；进度写入 `localStorage`。
- 数据校验测试：对每关执行 `solution` 序列，断言最终对方无合法着法且步数不超过 `moveLimit`；防止关卡数据写错。

## 风险与取舍

- 关卡数据需要人工校对；首批控制在 10–20 关，全部由测试验证解法。
- 经典古谱局面版权风险低（公版），但 FEN 与解法需重新录入校验，不直接复制第三方题库。
- 残局模式下悔棋语义与普通对局不同，M4 先采用“重来”代替悔棋。
