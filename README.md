# 中国象棋（Xiangqi）

一款使用 JavaFX 构建的跨平台中国象棋桌面游戏，支持人机对弈，并可接入外部 UCCI 引擎。

![Java](https://img.shields.io/badge/Java-17+-blue)
![JavaFX](https://img.shields.io/badge/JavaFX-21-blue)
![Maven](https://img.shields.io/badge/Maven-3.8+-orange)
![CI](https://github.com/jufeng9318/chess/actions/workflows/ci.yml/badge.svg)

## 功能特性

- **完整规则实现**：将帅出行、仕士拱卫、相象巡河、马走日、车走直线、炮翻山、兵卒渡河
- **将帅对面检测**：将帅同列且中间无子视为被将军，自动禁止形成将帅直接对脸
- **困毙判负**：无合法着法且未被将军（困毙）同样判负，不再误判为和棋
- **和棋与限着裁决**：三次重复局面判和、60 回合（120 半回合）自然限着判和、单方连续长将判负
- **AI 对弈**：Alpha-Beta 剪枝搜索 + PVS + LMR + 置换表 + Killer Move + History Heuristic + 静态搜索 + 开局库，支持三个难度等级；桌面端 HARD 支持多线程并行根搜索
- **外部引擎支持**：可通过 UCCI 协议接入 ElephantEye 等外部象棋引擎
- **游戏控制**：选子高亮、落点提示、吃子反馈、认输/和棋、新游戏/难度切换、悔棋
- **中文棋子显示**：红方楷体 / 黑方仿宋，符合传统象棋视觉规范
- **Web 端**：Canvas 响应式棋盘、鼠标/触摸交互、手机端紧凑工具栏与「更多」折叠菜单、安全区与触控适配、Web Worker AI、音效与设置持久化、PWA 离线可用
- **棋谱与复盘**：中文记谱着法列表、首/上/下/末步复盘导航、FEN 导入导出、棋谱保存/打开（`.xq.json`）、最近一局自动保存
- **AI 分析**：逐步评估分与最佳着法、评估条、失误/严重失误标记，支持进度显示与取消；外部 UCCI 引擎可选接入并失败自动回退内置引擎
- **残局闯关**：12 关经典杀法残局（按难度分组），支持步数上限、提示高亮（偏离解法后由引擎推荐）、重来、星级结算与进度保存
- **CLI 测试工具**：提供命令行接口，支持 FEN 局面解析与引擎基准测试
- **单元测试**：JUnit 5 覆盖棋子走法、将军/将帅对面、困毙、重复/限着/长将、认输/和棋与初始局面 perft

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+

### 构建与运行

```bash
# 编译全部模块
mvn compile

# 运行全部模块单元测试
mvn test

# 构建全部模块并运行测试（含 TeaVM 把 core 编译为 web/target/generated-webapp/js/gen/core.js）
mvn clean package

# 安装 core 并启动桌面端
mvn -pl desktop -am install -DskipTests
mvn -pl desktop javafx:run

# 运行引擎 CLI 工具
mvn -pl cli exec:java
```

> 提交前请确保 `mvn -B clean package` 通过；GitHub Actions 会在 push / pull request 时执行同一命令并校验 `web/target/generated-webapp/js/gen/core.js` 生成成功。

### Web 端构建与本地预览

```bash
# 重新生成 Web 端棋子子集字体（可选，依赖 fonttools + brotli）
./web/scripts/subset-fonts.sh

# 构建全部模块（TeaVM 会把 core 编译为 web/target/generated-webapp/js/gen/core.js）
mvn clean package

# 本地预览（Worker / Service Worker 需通过 http 访问，不能直接用 file://）
cd web/target/generated-webapp
python3 -m http.server 8765
# 浏览器打开 http://127.0.0.1:8765/
```

Web 端支持响应式棋盘、鼠标/触摸操作、Web Worker AI、认输/和棋、音效开关与设置持久化，并通过 `manifest.json` + `sw.js` 支持离线打开。

**手机端适配**：

- 窄屏（≤640px）顶部工具栏首行保留难度、新游戏、悔棋、残局闯关与「更多」，认输/和棋/音效/棋谱/FEN 等次要操作收进可展开的「更多」面板；≤360px 进一步压缩字号与间距。
- 按钮与触控区域高度提升至 42–44px，适配刘海屏与底部安全区（`viewport-fit=cover` + `env(safe-area-inset-*)`），并允许页面缩放。
- 棋盘按容器宽度缩放；结束浮层、残局列表、棋谱列表、分析栏与评估条均为窄屏重排，着法列表保持双列。
- 支持横竖屏（`manifest.json` 的 `orientation: any`）；修改前端静态资源后需同步递增 `sw.js` 的 `CACHE_NAME` 以刷新离线缓存。

> Windows 下需指定 JDK 17 路径：
> ```bash
> set JAVA_HOME="C:\Program Files\Java\jdk-17"
> mvn -pl desktop -am install -DskipTests
> mvn -pl desktop javafx:run
> ```

## 项目结构

```
chinese-chess/
├── core/src/main/java/com/chess/    # 纯 Java 核心（无 JavaFX / 进程 / IO 依赖）
│   ├── model/
│   │   ├── Board.java               # 棋盘（10×9 网格）
│   │   ├── Piece.java               # 棋子基类
│   │   ├── PieceType.java           # 棋子类型枚举
│   │   ├── Color.java               # 颜色枚举（RED/BLACK）
│   │   ├── Move.java                # 着法（execute/undo 支持搜索树）
│   │   └── MoveValidator.java       # 所有移动规则、将军检测、将帅对面检测
│   ├── pieces/
│   │   ├── King.java                # 将/帥
│   │   ├── Advisor.java             # 士/仕
│   │   ├── Elephant.java            # 象/相（含巡河限制）
│   │   ├── Horse.java               # 马（含蹩马腿）
│   │   ├── Chariot.java             # 车
│   │   ├── Cannon.java              # 炮/砲（含翻山吃子）
│   │   └── Pawn.java                # 兵/卒（含过河横向移动）
│   ├── game/
│   │   ├── GameSession.java         # 无 UI 对局状态机（回合/将军/重复/限着/认输和棋/残局流程）
│   │   ├── GameRecord.java          # 棋谱数据结构与序列化
│   │   ├── ChineseNotation.java     # 中文记谱转换
│   │   ├── PositionKey.java         # 局面键（重复/长将判定）
│   │   ├── puzzle/
│   │   │   ├── Puzzle.java          # 残局关卡模型（FEN/执方/步数/解法/提示/难度）
│   │   │   ├── PuzzleCodec.java     # 行式关卡文本解析
│   │   │   └── PuzzleLibrary.java   # 关卡库加载与按难度分组
│   │   └── ...                      # MoveRecord / PlyAnalysis / AiRunner / GameListener
│   └── resources/puzzles/classic.txt # 经典残局关卡数据（12 关）
│   └── ai/
│       ├── ChessAI.java             # Alpha-Beta 搜索 + PVS + LMR + 置换表 + 静态搜索
│       ├── Evaluator.java           # 局面评估（子力值 + PST + 王安全）
│       ├── OpeningBook.java         # 开局库
│       ├── EndgameTable.java        # 残局表
│       ├── PositionAnalyzer.java    # 单步局面分析
│       ├── RecordAnalysis.java      # 棋谱逐步分析
│       ├── ChessEngine.java         # 引擎接口
│       ├── OurEngine.java           # 自有引擎包装
│       └── Difficulty.java          # 难度枚举（EASY/MEDIUM/HARD）
├── desktop/src/main/
│   ├── java/com/chess/
│   │   ├── Main.java                # 桌面程序入口
│   │   ├── view/
│   │   │   ├── BoardCanvas.java     # JavaFX Canvas 绘制棋盘与棋子（含提示高亮）
│   │   │   ├── GameView.java        # 游戏主窗口与工具栏
│   │   │   └── PuzzleView.java      # 残局闯关窗口（关卡列表/提示/重来/星级）
│   │   ├── controller/
│   │   │   ├── GameController.java  # 状态机（玩家回合 → AI 思考 → 玩家回合）
│   │   │   └── FxAiRunner.java      # 后台 AI 搜索与 JavaFX 回调
│   │   ├── analysis/
│   │   │   └── RecordAnalyzer.java  # 复盘分析（后台执行、可取消）
│   │   ├── store/
│   │   │   ├── RecordStore.java     # 本地棋谱/最近对局存取（~/.xiangqi）
│   │   │   └── PuzzleProgressStore.java # 残局进度与最佳星级（~/.xiangqi/puzzle-progress.properties）
│   │   └── engine/
│   │       ├── ParallelChessAI.java # HARD 多线程并行根搜索
│   │       ├── ParallelOurEngine.java
│   │       ├── ExternalOrInternalEngine.java # 外部引擎失败回退
│   │       ├── EngineSettings.java  # 外部引擎配置
│   │       └── ElephantEyeEngine.java # 外部 UCCI 引擎适配器（可选）
│   └── resources/fonts/             # 楷体 / 仿宋字体
├── cli/src/main/java/com/chess/ai/
│   └── EngineCLI.java               # 引擎 CLI 测试工具（ucci/setboard/setside/go/bench/quit）
└── web/                             # Web 端（TeaVM 编译 core）
    ├── scripts/subset-fonts.sh      # 棋子字体子集化脚本
    ├── src/main/java/com/chess/web/
    │   └── ChessWebBridge.java      # @JSExport 桥接（状态 JSON / Worker 协议 / 棋谱 / 分析）
    └── src/main/webapp/             # 正式页面
        ├── index.html
        ├── css/style.css
        ├── js/{board.js,app.js,ai-worker.js}
        ├── js/gen/core.js           # TeaVM 构建产物
        ├── fonts/                   # 子集化 woff2 字体
        ├── icons/                   # PWA 图标
        ├── manifest.json
        └── sw.js                    # Service Worker（离线缓存）
```

## 棋谱、复盘与分析

- **着法列表**：桌面端右侧 / Web 端棋盘下方实时显示中文记谱（如 `炮二平五`、`马8进7`），当前步高亮。
- **复盘**：点击着法或导航按钮可只读查看任意历史步；对局结束后自动进入末步复盘（桌面端“返回对局”禁用）。
- **FEN 与棋谱文件**：支持 FEN 文本导入/导出与 `.xq.json` 棋谱保存/打开；非法 FEN 或非法着法会被拒绝且不改变当前对局。
- **最近对局**：桌面端保存至 `~/.xiangqi/recent.xq.json`，Web 端保存至 `localStorage`，下次打开自动恢复。
- **分析模式**：逐步给出评估分、最佳着法与失误/严重失误标记（分差 >150 为失误，>300 为严重失误），支持取消。
- **外部引擎**：桌面端“引擎设置”可启用 UCCI 引擎（如 Pikafish / ElephantEye）、选择可执行文件并测试连接；分析优先使用外部引擎，困难难度可选外部引擎，不可用时自动回退内置引擎。

## 残局闯关

- **关卡库**：`core/src/main/resources/puzzles/classic.txt` 内置 12 关经典杀法残局（双车错、兵助车杀、卧槽马、双马护车等），按简单/普通/困难分组，包含玩家执黑关卡（AI 先行）。
- **流程**：点击“残局闯关”（桌面端工具栏 / Web 端顶部）打开关卡列表；棋盘加载关卡 FEN，显示 `步数: 已走 / 上限`、提示次数与状态；玩家步数达到上限且未将死对方判闯关失败，对方无合法着法判闯关成功。
- **提示**：未偏离内置解法时高亮解法下一着；偏离后回退到引擎推荐着法并高亮起点/终点。
- **星级与进度**：无提示通关 3 星，使用 1 次提示 2 星，其余通关 1 星；桌面端进度保存至 `~/.xiangqi/puzzle-progress.properties`，Web 端保存至 `localStorage`（键 `xiangqi.puzzles`）。
- **重来**：残局模式使用“重来”恢复初始局面并清零步数与提示次数，不提供悔棋/认输/和棋。

## 规则说明

- **将帅对面**：将帅同列且中间无棋子时视为双方均被将军，任何导致己方将帅对面的着法都不合法。
- **困毙判负**：一方无合法着法时，无论是否被将军均判负（将死与困毙均为当前走子方获胜）。
- **三次重复**：同一局面（棋子布局 + 轮走方）第三次出现时判和；若重复区间内某方每一步都将军，则判该方长将负。
- **自然限着**：连续 60 回合（120 个半回合）无吃子且无兵卒前进时判和。
- **认输与和棋**：玩家可在自己回合点击工具栏“认输”或“和棋”结束对局。

## AI 算法

| 组件 | 实现方式 |
|------|---------|
| 搜索算法 | Alpha-Beta 剪枝 + PVS（主要变例搜索）+ LMR（延迟缩减） |
| 置换表 | Zobrist 哈希 + 定长数组，支持 ALPHA/BETA/EXACT 三种节点类型 |
| 着法排序 | MVV-LVA（吃子着法优先）+ Killer Move + History Heuristic |
| 动态搜索 | 深度 ≥4 时限制搜索宽度；静态搜索（Quiescence Search）解决地平线效应 |
| 期望窗口 | Aspiration Window，以上一层分数为中心开窗口加速搜索 |
| 时间控制 | 软时限 6 秒（停止加深）/ 硬时限 8 秒（中止搜索） |
| 评估函数 | 子力价值 + 位置加成表（PST）+ 王安全 + 过河兵增值 |
| 难度控制 | EASY=4层 / MEDIUM=6层 / HARD=10层（桌面端 HARD 多线程并行） |
| 开局库 | 内置常见开局着法，命中时直接返回并记录日志 |

### 子力价值

| 棋子 | 分值 |
|------|------|
| 将/帥 | 100000 |
| 车 | 1000 |
| 马 | 420 |
| 炮 | 450 |
| 仕/士 | 200 |
| 象/相 | 200 |
| 兵/卒 | 100 |

## 棋子字符说明

红方使用楷体，黑方使用仿宋，字符如下：

| 类型 | 红方 | 黑方 |
|------|------|------|
| 将帅 | 帥 | 將 |
| 仕士 | 仕 | 士 |
| 相象 | 相 | 象 |
| 马 | 馬 | 馬 |
| 车 | 車 | 車 |
| 炮砲 | 砲 | 炮 |
| 兵卒 | 兵 | 卒 |

## 已知限制

- 外部 UCCI 引擎需用户自备可执行文件（如 Pikafish / ElephantEye）并在桌面端“引擎设置”中配置路径；未配置时自动使用内置引擎。
- 内置 AI 为纯 Java 搜索：Web 端在 Web Worker 中单线程运行，HARD 难度单步思考可能耗时数秒；桌面端 HARD 使用多线程并行根搜索。
- 尚未内置云端棋谱；残局关卡为首批 12 关经典杀法，可在 `core/src/main/resources/puzzles/classic.txt` 继续扩充；开局库覆盖常见开局，非开局阶段由搜索计算。
- Web 端需通过 HTTP(S) 访问（不能直接 `file://`），以便启用 Web Worker、Service Worker 与 PWA 离线缓存。
- 桌面端依赖 JavaFX 21，需要 JDK 17+；Windows 下需手动指定 JDK 17 路径。

## 贡献与提交规范

- 提交信息遵循 [Conventional Commits](https://www.conventionalcommits.org/)：`<type>(<scope>): <摘要>`，常用 type 为 `feat`、`fix`、`chore`、`docs`、`test`、`refactor`，例如 `fix(ai): 修复 killer 着法比较`、`docs: 同步 README 与 CLAUDE`。
- 功能开发建议使用 `trae/agent-*` 分支，完成后合并到 `master` 并推送；每次开始工作前先 `git log` 确认包含最新提交。
- 提交前运行 `mvn -B clean package` 并确认 `web/target/generated-webapp/js/gen/core.js` 已生成；CI 会执行相同检查。
- 不要提交构建产物、日志、`.uploads/` 下的截图或临时二进制文件（已在 `.gitignore` 中忽略）。
- OpenSpec 变更完成后：勾选 `tasks.md`、将变更目录移入 `openspec/changes/archive/`、合并 delta specs 到 `openspec/specs/`，并同步更新 README / CLAUDE。

## 技术栈

- **Java 17** — 编程语言
- **JavaFX 21** — UI 框架
- **Maven** — 构建工具
- **Alpha-Beta 剪枝 + PVS + LMR** — AI 搜索算法
- **TeaVM 0.17** — 将 core 编译为 Web 端 JavaScript
- **JUnit 5** — 单元测试
- **GitHub Actions** — CI（构建、测试、校验 Web 产物）
