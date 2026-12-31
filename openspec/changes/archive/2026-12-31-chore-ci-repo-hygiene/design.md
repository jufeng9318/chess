# Design: chore-ci-repo-hygiene

## CI 工作流

```yaml
name: CI
on:
  push:
    branches: [master]
  pull_request:
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
          cache: maven
      - name: Build and test
        run: mvn -B clean package
      - name: Verify web output
        run: test -f web/target/generated-webapp/js/gen/core.js
```

- `mvn package` 会执行 surefire 测试（M1 已配置 JUnit 5）。
- 可选：缓存 `~/.m2`，上传 `web/target/generated-webapp` 作为 artifact 便于人工验收。

## 仓库清理

- `git rm --cached game-running.png` 与 `.uploads/` 下文件（保留本地文件，不再跟踪）。
- `.gitignore` 增加 `.uploads/`、`*.log`、`openspec/changes/archive/` 之外无需忽略项（archive 保留）。
- 分支策略：功能开发在 `trae/agent-*` 分支，完成后合并到 `master` 并推送；每次会话开始先确认 `git log` 包含最新提交。

## 文档同步

- README：功能特性按实际实现改写，补充 Web 端构建与本地预览、测试命令。
- CLAUDE：模块结构、构建/测试命令、TeaVM 注意事项、`core` 约束。
- 后续每个 OpenSpec 变更归档时同步更新 README/CLAUDE。

## 风险

- 合并 `master` 属于仓库历史操作，需在实施时确认无未提交改动并跑通 `mvn clean package`。
- 删除已跟踪的二进制文件会产生一次删除提交，需确认这些文件不再需要（原图仍可从历史中找回）。
