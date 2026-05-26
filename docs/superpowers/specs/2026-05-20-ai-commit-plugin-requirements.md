# AICommit-Moran IDEA 插件需求文档

## 1. 背景

开发者在日常提交代码时，经常需要根据 Git diff 手动总结本次变更。这个过程存在几个问题：

- 小改动频繁提交时，手写 commit message 比较重复。
- 大改动涉及多个文件时，容易漏掉关键变更点。
- 团队提交格式不统一，不利于后续生成 changelog 或审查记录。
- 中文项目中经常希望生成更符合业务语境的中文提交说明。

因此需要一个 `AICommit-Moran` 工具，能够在 IDEA 内读取当前项目的 Git 变更，并调用 AI 自动生成规范化 commit message。

## 2. 产品定位

`AICommit-Moran` 是一个面向 JetBrains IDEA 系列 IDE 的 AI 提交信息生成插件。

第一阶段目标不是自动提交代码，而是：

> 读取当前 Git diff，调用 OpenAI-compatible API 生成中文 Conventional Commits 风格提交信息，用户确认后复制或填入 IDEA Commit Message 输入框。

推荐架构为：

```text
核心能力层：AICommit-Moran Core / CLI
IDEA 插件层：界面、配置、读取 IDE 上下文、调用 Core
```

这样后续可以复用到：

- VS Code 插件
- 命令行工具
- Git hook
- Web 管理端
- CI 场景中的变更摘要

## 3. 目标用户

### 3.1 主要用户

- Java / Spring Boot 后端开发者
- 使用 IntelliJ IDEA 提交代码的开发者
- 需要规范化 commit message 的个人或团队
- 使用 OpenAI-compatible 中转站或自建模型 API 的用户

### 3.2 非目标用户

第一版暂不重点支持：

- 完全自动化 CI 提交流程
- 多人协作代码审查平台
- 复杂 PR 工作流管理
- 非 Git 版本控制系统

## 4. 核心目标

第一版 MVP 需要完成以下目标：

1. 能在 IDEA 中触发 AI 生成 commit message。
2. 能读取当前项目 Git 未提交变更。
3. 能调用用户配置的 OpenAI-compatible API。
4. 能生成中文 Conventional Commits 格式提交信息。
5. 能让用户预览、复制、重新生成。
6. 不自动执行 `git commit`，必须由用户确认。

## 5. 功能范围

## 5.1 MVP 功能

### 5.1.1 插件入口

至少提供一个入口：

```text
Tools -> AICommit-Moran: Generate Commit Message
```

可选增强入口：

```text
Git Commit 窗口按钮：AI Generate
右键菜单：Generate AI Commit Message
快捷键：用户自行配置
```

第一版优先实现 `Tools` 菜单入口，降低集成复杂度。

### 5.1.2 读取 Git diff

插件需要读取当前 IDEA 项目的 Git 变更。

支持范围：

- 当前项目未提交变更
- 已暂存变更，如果可以从 IDE API 获取
- 文件新增、修改、删除
- 文本文件 diff

第一版可暂不支持：

- 二进制文件内容分析
- 子模块 diff
- 大型 monorepo 的跨仓库 diff
- merge conflict 状态下的复杂解析

### 5.1.3 Diff 裁剪与摘要

为了避免请求过长，需要对 diff 做长度控制。

建议策略：

- 默认最大发送字符数：`12000` 到 `20000` 字符。
- 优先保留文件路径、hunk header、新增/删除行。
- 跳过明显无意义文件，例如：
  - `node_modules/`
  - `target/`
  - `build/`
  - `.idea/`
  - `*.class`
  - `*.jar`
  - `*.png`
  - `*.jpg`
- 超长文件只截取前若干个 diff hunk。
- 在 prompt 中明确提示 AI：diff 可能经过裁剪，不要编造不存在的内容。

### 5.1.4 AI 生成 Commit Message

生成格式默认使用 Conventional Commits。

类型范围：

```text
feat
fix
refactor
docs
style
test
chore
perf
build
ci
revert
```

默认输出语言：中文。

默认格式：

```text
fix: 修复用户资料保存后缺少反馈的问题

- 新增保存成功提示
- 补充接口失败时的错误提示
- 保持原有资料提交逻辑不变
```

标题要求：

- 简洁明确
- 不超过 72 个中文字符或尽量短
- 不使用句号结尾
- 不夸大 diff 中不存在的内容

正文要求：

- 变更较小时可以没有正文
- 变更较多时输出 2 到 5 条 bullet
- 聚焦实际变更，不写无依据的影响范围

### 5.1.5 预览弹窗

生成后展示预览弹窗。

弹窗内容：

```text
标题：AICommit-Moran Message

内容区域：可编辑文本框

按钮：
- 复制
- 重新生成
- 插入 Commit Message
- 关闭
```

第一版如果暂时无法插入 IDEA Commit 窗口，可以先只支持：

- 复制到剪贴板
- 用户手动粘贴

### 5.1.6 设置页面

插件需要提供配置入口：

```text
Settings -> Tools -> AICommit-Moran
```

配置项：

| 配置项 | 说明 | 默认值 |
| --- | --- | --- |
| Base URL | OpenAI-compatible API 地址 | `https://api.openai.com/v1` |
| API Key | 模型调用密钥 | 空 |
| Model | 模型名 | 用户填写 |
| Language | 输出语言 | 中文 |
| Commit Style | 提交格式 | Conventional Commits |
| Max Diff Chars | 最大 diff 字符数 | 12000 |
| Temperature | 生成随机性 | 0.2 |

API Key 必须使用 JetBrains PasswordSafe 保存，不应明文写入项目文件。

### 5.1.7 错误提示

需要覆盖以下错误：

- 当前项目不是 Git 仓库
- 当前没有未提交变更
- API Key 未配置
- Base URL 或 Model 未配置
- 网络请求失败
- API 返回 401 / 403
- 模型响应为空
- diff 超过限制且无法裁剪

错误提示应该面向普通开发者，例如：

```text
未检测到 Git 变更，请先修改文件后再生成 Commit Message。
```

而不是只展示异常堆栈。

## 5.2 第二阶段功能

MVP 稳定后再考虑：

1. 嵌入 IDEA Commit 窗口工具栏。
2. 一次生成多个候选提交信息。
3. 支持英文 commit message。
4. 支持团队自定义 prompt 模板。
5. 根据变更自动建议拆分多个 commit。
6. 生成 PR 描述。
7. 对变更做风险提示。
8. 支持最近 N 个 commit 的风格学习。
9. 支持 Git staged / unstaged 分开生成。
10. 支持命令行 `AICommit-Moran generate`。

## 6. 非功能需求

### 6.1 安全性

- API Key 使用 PasswordSafe 保存。
- 不上传 `.env`、密钥文件、证书等敏感文件内容。
- 对疑似敏感 diff 做脱敏或跳过提示。
- 默认不自动 commit，不自动 push。
- 请求失败时不记录完整 API Key。

### 6.2 性能

- 生成过程不能阻塞 IDEA UI 线程。
- AI 请求需要在后台任务中执行。
- 大 diff 需要先裁剪再请求。
- 请求需要设置超时时间，例如 60 秒。

### 6.3 兼容性

第一版建议兼容：

- IntelliJ IDEA Community / Ultimate
- 2023.3 及以上版本
- Git 项目
- macOS / Windows / Linux

### 6.4 可维护性

建议拆分为以下模块：

```text
ai/
  AiCommitClient.kt
  OpenAiCompatibleClient.kt
  PromptBuilder.kt

git/
  GitDiffService.kt
  DiffSanitizer.kt
  DiffTruncator.kt

settings/
  AiCommitSettings.kt
  AiCommitConfigurable.kt

ui/
  CommitPreviewDialog.kt

action/
  GenerateCommitMessageAction.kt
```

## 7. 推荐技术方案

### 7.1 插件技术栈

```text
Kotlin
Gradle Kotlin DSL
IntelliJ Platform Gradle Plugin
JetBrains UI DSL
Java HttpClient 或 OkHttp
```

### 7.2 AI API 协议

优先支持 OpenAI-compatible Chat Completions：

```http
POST /v1/chat/completions
Authorization: Bearer <API_KEY>
Content-Type: application/json
```

请求体示例：

```json
{
  "model": "gpt-4.1-mini",
  "temperature": 0.2,
  "messages": [
    {
      "role": "system",
      "content": "你是一个资深软件工程师，擅长根据 Git diff 编写规范 commit message。"
    },
    {
      "role": "user",
      "content": "请根据下面 diff 生成中文 Conventional Commit..."
    }
  ]
}
```

### 7.3 Prompt 模板

默认 prompt：

```text
你是一个资深软件工程师，请根据下面的 Git diff 生成一个中文 commit message。

要求：
1. 使用 Conventional Commits 格式。
2. 类型只能从 feat, fix, refactor, docs, style, test, chore, perf, build, ci, revert 中选择。
3. 标题简洁，不超过 72 个字符。
4. 如果变更较多，补充 2-5 条 bullet 描述。
5. 不要编造 diff 中不存在的内容。
6. 如果 diff 经过裁剪，只根据已提供内容总结。
7. 只输出 commit message，不要输出解释。

Git diff:
{{diff}}
```

## 8. 用户流程

### 8.1 首次使用

```text
安装插件
  ↓
打开 Settings -> Tools -> AICommit-Moran
  ↓
配置 Base URL、API Key、Model
  ↓
保存配置
  ↓
修改代码
  ↓
Tools -> AICommit-Moran: Generate Commit Message
  ↓
预览生成结果
  ↓
复制或插入提交信息
```

### 8.2 日常使用

```text
修改代码
  ↓
点击 Generate Commit Message
  ↓
AI 生成
  ↓
用户编辑确认
  ↓
手动提交
```

## 9. 验收标准

### 9.1 基础验收

- 未配置 API Key 时，能提示用户先配置。
- 非 Git 项目中点击生成，能提示不是 Git 仓库。
- 没有变更时，能提示没有可生成的 diff。
- 有变更时，能生成中文 commit message。
- 生成结果可以复制到剪贴板。
- API Key 不会明文出现在项目目录或日志中。

### 9.2 Commit 质量验收

对于简单 bug 修复 diff，结果应类似：

```text
fix: 修复登录状态判断异常
```

对于多文件功能变更，结果应类似：

```text
feat: 新增用户资料编辑功能

- 新增用户资料保存接口调用
- 补充保存成功和失败提示
- 调整个人中心资料表单交互
```

### 9.3 稳定性验收

- API 超时时，IDEA 不会卡死。
- 大 diff 可以裁剪并继续生成。
- 网络失败时显示明确错误。
- 重新生成不会复用过期错误状态。

## 10. 明确不做的内容

第一版不做：

- 自动执行 `git commit`
- 自动 push
- 自动创建 Pull Request
- 代码审查平台
- 团队账号系统
- 云端保存用户 diff
- 完整 changelog 系统
- 多 IDE 同时支持

## 11. 风险与对策

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| diff 太长 | 请求失败或费用高 | 做裁剪和文件过滤 |
| AI 编造内容 | commit 不准确 | prompt 约束 + 用户预览确认 |
| API Key 泄露 | 安全风险 | 使用 PasswordSafe，不写日志 |
| IDEA Commit 窗口集成复杂 | MVP 延迟 | 第一版先弹窗复制 |
| 不同模型返回格式不一致 | 解析困难 | 要求只输出纯文本 commit message |
| 网络不稳定 | 使用体验差 | 超时、错误提示、允许重试 |

## 12. 里程碑建议

### Milestone 1：最小可用

- 插件项目初始化
- Tools 菜单入口
- 读取 Git diff
- 固定 prompt
- 调 OpenAI-compatible API
- 弹窗展示结果
- 复制到剪贴板

### Milestone 2：可配置

- 设置页面
- 保存 Base URL / Model / Language / Max Diff Chars
- PasswordSafe 保存 API Key
- 错误提示完善

### Milestone 3：体验增强

- 重新生成
- 插入 IDEA Commit Message
- 多候选结果
- staged / unstaged 选择

### Milestone 4：跨端复用

- 抽离核心 CLI
- VS Code 插件复用
- Git hook 支持
- PR 描述生成

## 13. 推荐第一版最终交付形态

第一版建议交付为：

```text
一个可安装的 IDEA 插件 zip
```

用户安装后可以完成：

```text
配置模型 -> 修改代码 -> 点击 Tools 菜单 -> AI 生成 commit message -> 复制 -> 手动提交
```

这是最小、实用、风险低的版本。
