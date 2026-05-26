# AICommit-Moran

AICommit-Moran 是一个 IntelliJ IDEA 插件，用于根据当前项目的 Git 变更自动生成 Commit Message。插件可以从 IDEA 的 Commit 窗口或 Tools 菜单触发，读取 staged、unstaged 以及 Commit 窗口中已勾选的文件变更，然后通过 OpenAI-compatible API 或本机 AI CLI 生成可编辑的提交信息。

它不会自动执行 `git commit` 或 `git push`，只负责生成并写入提交信息，最终提交仍由开发者确认。

## 功能特性

- 在 `Tools` 菜单中提供 `AICommit-Moran: Generate Commit Message` 入口。
- 集成 IDEA Commit/VCS 工具栏，可在 Commit 窗口内直接生成提交信息。
- 优先根据 Commit 窗口中已勾选的文件生成 Commit Message；未勾选时回退到当前项目全部 Git 变更。
- 支持 staged、unstaged 以及未跟踪新文件。
- 支持 OpenAI-compatible `/chat/completions` 接口。
- 支持从 `{Base URL}/models` 获取模型列表，也允许手动填写模型名。
- 支持本机 CLI Provider：Claude Code、Gemini CLI、Codex CLI。
- 支持多种提交风格：Conventional Commit、简洁中文、详细中文、English Conventional Commit、自定义 Prompt。
- 支持输出语言选择：中文、English、日本語、한국어。
- 支持敏感文件过滤，默认跳过 `.env`、密钥、证书、token、password、secret 等相关文件。
- API Key 使用 JetBrains PasswordSafe 保存，不写入项目文件。
- 生成结果优先直接写入 Commit Message 输入框；已有内容时可选择覆盖、追加或取消。
- 没有 Commit 上下文时使用预览弹窗，支持复制和重新生成。
- AI 请求在后台任务中执行，避免阻塞 IDEA UI。

## 安装方式

当前项目会构建出 IDEA 插件 zip 包，可在 IDEA 中手动安装。

```bash
gradle buildPlugin
```

构建完成后，在 IDEA 中打开：

```text
Settings / Preferences -> Plugins -> Install Plugin from Disk...
```

选择生成的插件包：

```text
build/distributions/AICommit-Moran-<version>.zip
```

安装后重启 IDEA 即可使用。

## 配置说明

安装插件后，打开：

```text
Settings / Preferences -> Tools -> AICommit-Moran
```

### OpenAI Compatible

选择 `Provider Type = OpenAI Compatible` 后，需要配置：

- `Base URL`：OpenAI-compatible API 地址，例如 `https://api.openai.com/v1`。
- `API Key`：接口密钥，会保存到 JetBrains PasswordSafe。
- `Model`：模型名称，可点击刷新模型列表，也可以手动输入。
- `Language`：提交信息输出语言。
- `Commit Style`：提交信息风格。
- `Max Diff Chars`：发送给模型的最大 diff 字符数。
- `Temperature`：生成随机性，范围为 `0` 到 `2`。

配置完成后可以点击“测试连接”验证接口是否可用。

### Local CLI

选择 `Provider Type = Local CLI` 后，可以使用本机已登录的 AI CLI 生成提交信息。目前内置预设包括：

- Claude Code
- Gemini CLI
- Codex CLI

插件会通过 shell 调用对应命令，并优先读取临时输出文件中的最终回答，避免把 CLI 日志写入 Commit Message。

Local CLI 模式下不需要配置 Base URL、API Key、Model 和 Temperature。配置完成后可以点击“测试 CLI”验证本机命令是否可用。

## 使用流程

1. 在 IDEA 中打开一个 Git 项目。
2. 修改代码并打开 Commit 窗口。
3. 勾选本次准备提交的文件。
4. 点击 Commit 窗口工具栏中的 `AICommit-Moran: Generate Commit Message`。
5. 插件读取已勾选文件的 diff，并调用配置的 AI Provider。
6. 生成结果会直接写入 Commit Message 输入框。
7. 检查并按需编辑提交信息，然后手动提交。

如果从 `Tools` 菜单触发，插件会读取当前项目全部 Git 变更。

## 敏感文件过滤

插件会在发送 diff 给 AI 前过滤敏感路径。默认规则包括：

```text
.env
.env.*
*.pem
*.key
*.p12
*.pfx
*.jks
*.keystore
id_rsa
id_ed25519
*secret*
*password*
*passwd*
*token*
*credential*
```

可以在 `Sensitive Ignore Patterns` 中按行自定义规则。支持 `*` 和 `?`，以 `#` 开头的行会被视为注释。

## 本地开发

项目使用 Gradle Kotlin DSL 和 Java 17。

常用命令：

```bash
gradle runIde
gradle buildPlugin
```

当前构建脚本使用 IntelliJ Platform Gradle Plugin 1.x，并通过本地 IDEA SDK 路径构建：

```kotlin
intellij {
    localPath.set("$projectDir/.idea-sdk/idea-contents")
    plugins.set(listOf("Git4Idea"))
}
```

如果在新机器上开发，需要准备对应的本地 IDEA SDK 目录，或调整 `build.gradle.kts` 中的 IntelliJ Platform 配置。

## 项目结构

```text
src/main/java/com/moran/aicommit/action/
  GenerateCommitMessageAction.java      # 插件主入口，负责读取上下文、生成并写入 Commit Message

src/main/java/com/moran/aicommit/ai/
  AiCommitClient.java                   # OpenAI-compatible API 客户端
  LocalCliCommitClient.java             # 本机 CLI Provider 客户端
  PromptBuilder.java                    # Commit Message Prompt 构造

src/main/java/com/moran/aicommit/git/
  GitDiffService.java                   # Git diff 读取与按文件过滤
  SensitivePathFilter.java              # 敏感路径过滤
  DiffSanitizer.java                    # diff 清理
  DiffTruncator.java                    # diff 截断

src/main/java/com/moran/aicommit/settings/
  AiCommitConfigurable.java             # IDEA Settings 配置页
  AiCommitSettings.java                 # 插件配置持久化与 API Key 保存

src/main/java/com/moran/aicommit/ui/
  CommitPreviewDialog.java              # 无 Commit 上下文时的预览弹窗

src/main/resources/META-INF/plugin.xml  # 插件元信息、配置页和 action 注册
src/main/resources/icons/               # 工具栏图标
```


## 当前限制

- 当前版本主要面向 IntelliJ IDEA / JetBrains IDE 的 Git 项目使用。
- Commit 窗口按勾选文件生成依赖 IDEA 提供的 Commit Workflow 上下文；从 Tools 菜单触发时会按当前项目全部 Git 变更生成。
- 模型列表依赖 OpenAI-compatible Provider 是否支持 `/models` 接口；如果不支持，可以手动填写模型名。
- Local CLI 模式要求本机已安装并登录对应 CLI，且 IDEA 运行环境能够找到相关命令。
- 当前构建配置依赖本地 IDEA SDK 目录，新环境需要重新准备或调整 Gradle 配置。

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
