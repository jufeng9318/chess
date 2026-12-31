# Change: chore-ci-repo-hygiene

## Why

- 没有 CI：规则与 AI 回归只能靠手工验证，M1 引入的测试无法自动执行。
- 仓库包含非源码产物：`game-running.png`、`.uploads/` 下的用户截图被提交进 Git。
- 提交信息全部是自动生成的 `feat: Run Game Application`，无法追溯变更内容。
- README/CLAUDE 与实现不一致（如“禁止将帅对面”“和棋/认输判定”“外部引擎支持”）。
- `master` 尚未包含多模块与 Web 改造，且新会话会从 `origin/master` 重新克隆，导致工作反复丢失。

## What Changes

- 新增 GitHub Actions CI：JDK 17 下执行 `mvn -B clean package`（含 `mvn test`），并校验 `web/target/generated-webapp/js/gen/core.js` 生成成功。
- 从 Git 移除 `game-running.png` 与 `.uploads/` 下的二进制文件，`.gitignore` 增加 `.uploads/` 等规则。
- 约定提交信息格式（Conventional Commits：`feat/fix/chore/docs/test/refactor(scope): 摘要`）。
- 同步 README 与 CLAUDE：功能列表、构建/测试/Web 预览命令、模块结构、已知限制。
- 将 `trae/agent-*` 分支的改动合并到 `master` 并推送，避免新克隆丢失工作。

## Impact

- 无能力规范（`openspec/specs/`）变更；仅工程配置、仓库内容与文档。
- 涉及：`.github/workflows/ci.yml`、`.gitignore`、`README.md`、`CLAUDE.md`、Git 历史与分支。
