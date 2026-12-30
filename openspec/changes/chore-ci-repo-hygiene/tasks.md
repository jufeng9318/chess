# Tasks: chore-ci-repo-hygiene

## 1. CI

- [ ] 1.1 新增 `.github/workflows/ci.yml`：JDK 17、`mvn -B clean package`、校验 `core.js` 生成
- [ ] 1.2 可选：上传 `web/target/generated-webapp` artifact
- [ ] 1.3 在 PR/推送时确认 CI 通过

## 2. 仓库清理

- [ ] 2.1 `git rm --cached game-running.png` 与 `.uploads/` 下已跟踪文件
- [ ] 2.2 `.gitignore` 增加 `.uploads/`、`*.log`
- [ ] 2.3 确认 `mvn clean package` 与 `git status` 干净

## 3. 文档与规范

- [ ] 3.1 README 同步实际功能、构建/测试/Web 预览命令与已知限制
- [ ] 3.2 CLAUDE 同步模块结构、TeaVM 注意事项与 `core` 约束
- [ ] 3.3 约定提交信息格式（Conventional Commits）并写入 README 或 CONTRIBUTING
- [ ] 3.4 将最新 `trae/agent-*` 分支合并到 `master` 并推送
- [ ] 3.5 本地验证 `mvn test` 与 `mvn clean package` 全部通过
