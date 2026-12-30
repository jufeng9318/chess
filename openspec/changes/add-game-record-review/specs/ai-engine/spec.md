## ADDED Requirements

### Requirement: 外部引擎可配置接入
桌面端 SHALL 允许用户在设置中启用并指定外部 UCCI 引擎（如 Pikafish、ElephantEye），用于分析或最高难度对弈；启动失败或未配置时 SHALL 回退到内置引擎且不阻断对局。

#### Scenario: 外部引擎可用
- **WHEN** 用户配置了有效引擎路径并启用
- **THEN** 分析请求通过 UCCI 发送 `position fen ...` 与 `go`，返回最佳着法

#### Scenario: 外部引擎不可用回退
- **WHEN** 引擎路径不存在或启动失败
- **THEN** 记录错误提示，后续请求使用内置 `ChessAI`，对局正常进行
