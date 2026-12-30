# Tasks: fix-xiangqi-rules

## 1. 规则修复

- [x] 1.1 在 `core/.../model/MoveValidator.java` 的 `isCheck` 中加入 `isKingsFacing(board)` 判定
- [x] 1.2 在 `core/.../game/GameSession.java` 的 `checkGameOver` 中把困毙改为判负（移除 `onDraw()` 调用）
- [x] 1.3 在 `core/.../ai/ChessAI.java` 的 `alphaBeta` 中把无合法着法统一返回负将杀分
- [x] 1.4 更新 `README.md` 的规则说明（将帅对面、困毙、和棋/认输）

## 2. 重复局面、自然限着与长将

- [x] 2.1 新增 `core/.../game/PositionKey.java`：生成含轮走方的局面签名
- [x] 2.2 在 `GameSession` 中维护 `positionHistory` 与 `halfMoveClock`，在走子、悔棋、重开时正确更新
- [x] 2.3 实现长将判负、三次重复判和、60 回合自然限着判和，并触发 `onGameOver`
- [x] 2.4 补充单测覆盖三种裁决以及悔棋后计数回退

## 3. 认输与和棋

- [x] 3.1 在 `GameSession` 增加 `resign()` 与 `agreeDraw()`（非玩家回合/已结束忽略）
- [x] 3.2 `GameController` 暴露方法，`GameView` 工具栏增加“认输”“和棋”按钮
- [x] 3.3 补充单测覆盖认输、和棋与状态保护

## 4. 测试基建

- [x] 4.1 根 `pom.xml` 配置 JUnit 5 与 `maven-surefire-plugin`，`core/pom.xml` 添加测试依赖
- [x] 4.2 新增 `MoveValidatorTest`（各棋子走法、蹩马腿、塞象眼、炮翻山、兵过河、将帅对面、牵制送将）
- [x] 4.3 新增 `GameSessionTest`（选子/落子/AI/悔棋/重开/困毙/重复/限着/长将/认输/和棋）
- [x] 4.4 新增 `PerftTest`（标准开局深度 1–2 合法着法数快照）
- [x] 4.5 `mvn test` 全部通过

## 5. 验收

- [x] 5.1 桌面端手工验证：对脸着法被禁止、困毙判负、重复/限着/长将提示正确、认输/和棋按钮可用
- [x] 5.2 Web 端桥接仍可构建（`mvn clean package` 成功，`core.js` 生成）
- [x] 5.3 归档变更并将 delta specs 合并到 `openspec/specs/`
