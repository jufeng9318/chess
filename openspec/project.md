# 项目上下文

## 简介

中国象棋（Xiangqi）单机游戏，提供 JavaFX 桌面端与浏览器网页端，目标是“离线单机 + 网页”共用同一套 Java 规则与 AI 核心。

## 当前基线

- 基线提交：`9e7bdfa`（分支 `trae/agent-WYbi0l` / `trae/agent-8K6sht`，master 尚未合并）
- 已完成：多模块拆分（`core` / `desktop` / `cli` / `web`）、`GameSession` 无 UI 状态机、桌面端可完整对弈、TeaVM 将 core 编译为 `web/target/generated-webapp/js/gen/core.js` 并通过测试页验证。
- 未完成：Web 端正式界面与 Web Worker AI（`ChessWebBridge.PendingAiRunner` 为占位）、规则缺陷修复（M1）、AI 搜索缺陷修复（M5）、棋谱/复盘/残局等增值功能。

## 架构

| 模块 | 职责 | 约束 |
|---|---|---|
| `core` | `model` / `pieces` / `ai` / `game` | 纯 Java；禁止 JavaFX、进程、文件 IO、`java.util.concurrent` |
| `desktop` | JavaFX 界面、`FxAiRunner`、`ParallelChessAI`、`ElephantEyeEngine` | 可依赖 JavaFX 与多线程 |
| `cli` | `EngineCLI` 协议与 bench 工具 | 依赖 `core` |
| `web` | `ChessWebBridge`（`@JSExport`）、静态资源 `webapp/` | TeaVM 编译 `core`；导出方法必须用 `@JSExport` |

## 关键约定

- 包名保持 `com.chess.*`。
- AI 并行只在 `desktop`（`ParallelChessAI` / `ParallelOurEngine`）；`core` 的 `ChessAI` 必须保持单线程以兼容 TeaVM。
- 走子规则集中在 `MoveValidator`；对局状态机在 `GameSession`，通过 `GameListener` 通知 UI、`AiRunner` 异步请求 AI。
- TeaVM 导出使用 `org.teavm.jso.JSExport`，Java 方法名即 JS 全局函数名（`@teavm.interop.Export` 无效）。
- 注释与界面文案使用中文；现有状态文案：`红方回合`、`AI思考中...`、`游戏结束`。

## 构建与验证

```bash
mvn clean package                                   # 全部模块 + TeaVM 生成 core.js
mvn -pl desktop -am install -DskipTests
mvn -pl desktop javafx:run                          # 桌面端
mvn -pl cli exec:java                               # 引擎 CLI
```

- 目标：引入 JUnit 5，`mvn test` 覆盖 core 规则与 AI 回归（见 `changes/fix-xiangqi-rules`）。
- Web 产物位于 `web/target/generated-webapp/`，可用任意静态服务器打开验证。

## 已知问题

1. `MoveValidator.isCheck` 未包含将帅对面，`isKingsFacing` 只在 `Evaluator` 使用，非法对脸着法可通过。
2. 困毙（无合法着法且未被将军）在 `GameSession` 与 `ChessAI` 中被判和棋，按象棋规则应为负。
3. 缺少重复局面、60 回合自然限着、长将判负，以及认输/和棋操作。
4. Web 端不能完整对弈（`PendingAiRunner` 不回调、无正式 Canvas UI、无 Worker）。
5. AI：killer 用 `==` 比较新建 `Move` 失效、静态搜索未过滤送将着法、`depth>=4` 硬截断 12 着、开局库哈希未校验局面。
6. 工程：无单元测试与 CI；仓库含 `game-running.png`、`.uploads/` 等非源码产物；README 部分功能描述与实现不符。
