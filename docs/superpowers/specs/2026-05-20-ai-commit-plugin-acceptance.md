# AICommit-Moran IDEA 插件验收记录

## 验收目标

按照 `2026-05-20-ai-commit-plugin-requirements.md` 完成 AICommit-Moran IDEA 插件 MVP，并按需求中的验收标准检查。

## 构建验收

已执行构建命令：

```bash
/Users/ranmoanran/.gradle/wrapper/dists/gradle-8.7-bin/bhs2wmbdwecv87pi65oeuq5iu/gradle-8.7/bin/gradle buildPlugin
```

结果：

```text
BUILD SUCCESSFUL
```

产物：

```text
build/distributions/AICommit-Moran-0.8.10.zip
```

## 功能验收清单

| 需求 | 验收结果 | 证据 |
| --- | --- | --- |
| IDEA 插件项目独立目录 | 通过 | `AICommit-Moran/` |
| 需求文档放入项目目录 | 通过 | `docs/superpowers/specs/2026-05-20-ai-commit-plugin-requirements.md` |
| Tools 菜单入口 | 通过 | `plugin.xml` 注册 `ToolsMenu` 与 `GenerateCommitMessageAction` |
| 嵌入 IDEA Commit 窗口工具栏 | 通过 | `plugin.xml` 注册到 `Vcs.MessageActionGroup`，避免被 `ChangesView.CommitToolbar` 引用后重复展示 |
| Settings 配置页 | 通过 | `plugin.xml` 注册 `applicationConfigurable`，displayName 为 `AICommit-Moran`，实现 `AiCommitConfigurable` |
| 用户可见名称统一 | 通过 | Settings、弹窗标题、通知、配置提示统一使用 `AICommit-Moran` |
| 项目和产物名称统一 | 通过 | 项目目录、Gradle `rootProject.name`、构建产物 zip/jar 统一使用 `AICommit-Moran` |
| Base URL / API Key / Model / Language / Max Diff Chars / Temperature 配置 | 通过 | `AiCommitConfigurable.java` 与 `AiCommitSettings.java` |
| Provider Type 配置 | 通过 | 支持 OpenAI Compatible 与 Local CLI |
| Local CLI Provider | 通过 | `LocalCliCommitClient.java` 支持 Claude Code、Gemini CLI、Codex CLI 三种固定预设 |
| CLI 配置简化 | 通过 | CLI Preset 移除 Custom，配置页隐藏 CLI Command Template，由插件内部按预设管理命令 |
| CLI 测试 | 通过 | `AiCommitConfigurable.java` 提供 `测试 CLI` 按钮 |
| Model 自动获取 | 通过 | `AiCommitClient.java` 请求 `/models`，`AiCommitConfigurable.java` 使用可编辑下拉框展示并保留手动输入 |
| Language 下拉选择 | 通过 | `AiCommitConfigurable.java` 内置中文、English、日本語、한국어 |
| Commit Style 下拉选择 | 通过 | `AiCommitConfigurable.java` 内置 Conventional Commit、简洁中文、详细中文、English Conventional Commit、Custom |
| 内置 Commit Style 结构化 Prompt | 通过 | `PromptBuilder.java` 为每种非 Custom 风格提供输出骨架、示例和禁止项，提升 CLI 输出稳定性 |
| 自定义 Prompt 模板 | 通过 | `AiCommitConfigurable.java` 提供 Custom Prompt Template，多行输入支持 `{{diff}}`、`{{language}}`、`{{commitStyle}}` |
| 配置项动态显隐 | 通过 | Custom Prompt Template 仅在 Commit Style=Custom 时显示；OpenAI/Local CLI 相关配置按 Provider Type 显隐 |
| Local CLI PATH 兼容 | 通过 | `LocalCliCommitClient.java` 统一通过登录 shell 执行命令，并加载 `~/.zprofile` / `~/.zshrc` |
| CLI 模式无需 Model | 通过 | Local CLI Provider 下隐藏 Model 行，配置校验只要求 CLI Preset |
| 测试按钮位置优化 | 通过 | OpenAI 测试连接按钮位于 Model 行右侧；Local CLI 测试按钮位于 CLI Preset 行右侧 |
| Codex CLI 日志过滤 | 通过 | 支持 `{{outputFile}}`，Codex 默认命令使用 `--output-last-message`，并在无输出文件时提取最终回答 |
| Claude/Gemini CLI 日志过滤 | 通过 | Claude 与 Gemini 默认命令重定向到 `{{outputFile}}`，插件统一优先读取最终输出文件 |
| 测试连接 | 通过 | `AiCommitConfigurable.java` 调用 `AiCommitClient.testConnection()` |
| 配置项范围保护 | 通过 | `AiCommitSettings.java` 规范化 Base URL、Max Diff Chars 和 Temperature |
| API Key 安全保存 | 通过 | `AiCommitSettings.java` 使用 `PasswordSafe` |
| 读取当前 Git diff | 通过 | `GitDiffService.java` 调用 `git diff` |
| 支持 staged changes | 通过 | `GitDiffService.java` 调用 `git diff --cached` |
| 按 Commit 窗口勾选文件生成 | 通过 | `GenerateCommitMessageAction.java` 读取 `CommitWorkflowUi.getIncludedChanges()`，`GitDiffService.java` 按文件路径执行 diff |
| Commit 窗口未勾选默认全量生成 | 通过 | 没有 included changes / unversioned files 时 fallback 到全项目 diff |
| 支持勾选未跟踪新文件 | 通过 | `GenerateCommitMessageAction.java` 读取 `CommitWorkflowUi.getIncludedUnversionedFiles()`，`GitDiffService.java` 构造新文件 diff section |
| 敏感文件过滤 | 通过 | `SensitivePathFilter.java` 根据配置的 Sensitive Ignore Patterns 跳过文件 |
| 敏感文件过滤规则可配置 | 通过 | `AiCommitConfigurable.java` 提供 `Sensitive Ignore Patterns` 多行输入，`AiCommitSettings.java` 持久化规则 |
| Diff 过滤与裁剪 | 通过 | `DiffSanitizer.java`、`DiffTruncator.java` |
| OpenAI-compatible API | 通过 | `AiCommitClient.java` 调用 `/chat/completions` |
| Chat Completions JSON 解析 | 通过 | `AiCommitClient.java` 使用 Gson 解析 `choices[0].message.content` |
| 中文 Conventional Commits Prompt | 通过 | `PromptBuilder.java` |
| 后台任务执行，避免阻塞 UI | 通过 | `GenerateCommitMessageAction.java` 使用 `Task.Backgroundable` |
| Commit Message 直接写入 | 通过 | `GenerateCommitMessageAction.java` 通过 `VcsDataKeys.COMMIT_MESSAGE_CONTROL` / `VcsDataKeys.COMMIT_WORKFLOW_UI` 写入 |
| 已有 Commit Message 保护 | 通过 | 已有内容时提示选择覆盖、追加到下方或取消 |
| 写入成功非打断提示 | 通过 | 使用 IDEA notification 提示，不再弹信息对话框 |
| 预览弹窗 fallback | 通过 | 没有 Commit 上下文时使用 `CommitPreviewDialog.java` |
| 复制结果 | 通过 | `CommitPreviewDialog.java` 使用 `CopyPasteManager` |
| 重新生成 | 通过 | `CommitPreviewDialog.java` 提供 `重新生成` action |
| 不自动 commit / 不自动 push | 通过 | 代码中没有执行 `git commit` / `git push` |
| 非 Git 项目错误提示 | 通过 | `GitDiffService.java` 异常文案 + action 弹窗展示 |
| 无变更提示 | 通过 | `GenerateCommitMessageAction.java` 判断 blank diff |
| API 未配置提示 | 通过 | `GenerateCommitMessageAction.java` 调用前检查 `isConfigured()` |
| AI 请求失败提示 | 通过 | `AiCommitClient.java` 抛出 HTTP 状态错误，action 弹窗展示 |
| 插件详情 Overview | 通过 | `plugin.xml` 提供完整 HTML description |
| What's New | 通过 | `plugin.xml` 提供 `change-notes` |
| 插件图标 | 通过 | `META-INF/pluginIcon.svg` 与 `META-INF/pluginIcon_dark.svg` |
| Action 图标 | 通过 | `plugin.xml` action 绑定 `/icons/aiCommit.svg` |

## 已知限制

1. 当前使用本机 IDEA SDK 副本 `.idea-sdk/idea-contents` 构建；换机器后需要重新准备 SDK 或升级 Gradle 插件配置。
2. 构建时基于 IntelliJ Platform Gradle Plugin 1.x，对本机 IDEA 2024.3 会有升级到 2.x 的提示；当前不影响 `buildPlugin` 产物生成。
3. 测试连接会真实请求用户配置的 AI 接口，失败时只展示状态和截断后的错误内容。
4. Commit 窗口按勾选文件生成依赖 IDEA 的 Included Changes；从 Tools 菜单触发时仍按整个项目 diff 生成。
5. 模型列表依赖 OpenAI-compatible `/models` 接口；如果中转站不支持，Model 下拉框仍可手动输入。
6. Sensitive Ignore Patterns 支持 `*` 和 `?` glob 规则；以 `#` 开头的行视为注释。

## 结论

MVP+ 验收通过：插件已具备从 IDEA 菜单和 Commit/VCS 工具栏触发、按 Commit 窗口勾选文件生成或未勾选时全项目读取 Git diff、支持未跟踪新文件、自定义敏感文件过滤规则、调用 AI、自动获取模型列表、下拉选择输出语言和提交风格、生成提交信息、优先写入 Commit Message、已有内容写入确认、无 Commit 上下文时预览/复制/重新生成、安全配置 API Key、测试连接、配置范围保护和 JSON 响应解析的核心流程。
