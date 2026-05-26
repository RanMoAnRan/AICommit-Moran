package com.moran.aicommit.ai;

public final class PromptBuilder {
    private PromptBuilder() {
    }

    public static String build(String diff, String language, String commitStyle, String customPromptTemplate) {
        String outputLanguage = language == null || language.isBlank() ? "中文" : language;
        String style = commitStyle == null || commitStyle.isBlank() ? "Conventional Commit" : commitStyle;
        if ("Custom".equals(style)) {
            return buildCustomPrompt(diff, outputLanguage, style, customPromptTemplate);
        }
        String styleRules = switch (style) {
            case "简洁中文" -> """
                    输出结构：
                    <一句中文提交信息>

                    示例：
                    优化配置页显示逻辑

                    规则：
                    1. 只输出一行中文提交信息。
                    2. 不使用 Conventional Commits 前缀。
                    3. 标题不超过 50 个中文字符。
                    4. 不输出正文、bullet、解释、Markdown 标题或代码块。
                    5. 不要编造 diff 中不存在的内容。
                    """;
            case "详细中文" -> """
                    输出结构：
                    <一句中文标题>

                    - <关键变更 1>
                    - <关键变更 2>

                    示例：
                    优化配置页和本地 CLI 生成体验

                    - 调整配置项显隐逻辑
                    - 改进本地 CLI 输出解析

                    规则：
                    1. 标题使用中文，概括主要变更，不超过 72 个字符。
                    2. 正文必须使用 2-5 条中文 bullet，覆盖关键文件和行为变化。
                    3. bullet 必须以 "- " 开头。
                    4. 不输出解释、Markdown 标题、代码块或额外前后缀。
                    5. 不要编造 diff 中不存在的内容。
                    6. 如果 diff 经过裁剪，只根据已提供内容总结。
                    """;
            case "English Conventional Commit" -> """
                    Output format:
                    <type>(optional-scope): <subject>

                    - <change 1>
                    - <change 2>

                    Example:
                    fix(settings): hide custom prompt unless selected

                    - Update settings visibility rules
                    - Keep CLI-only fields hidden for OpenAI provider

                    Rules:
                    1. Use Conventional Commits format for the first line.
                    2. Type must be one of feat, fix, refactor, docs, style, test, chore, perf, build, ci, revert.
                    3. Subject must be concise, imperative, and under 72 characters.
                    4. Use English only.
                    5. If there is only one small change, output only the first line.
                    6. If there are multiple meaningful changes, add 2-5 bullet points after one blank line.
                    7. Bullets must start with "- ".
                    8. Do not output explanations, Markdown headings, code fences, or prefixes like "Commit message:".
                    9. Do not invent anything not shown in the diff.
                    """;
            default -> """
                    输出结构：
                    <type>(可选 scope): <中文标题>

                    - <关键变更 1>
                    - <关键变更 2>

                    示例：
                    fix(settings): 隐藏非 Custom 模式的 Prompt 模板

                    - 根据提交风格动态切换自定义模板显示状态
                    - 切换 Provider 时隐藏不相关配置项

                    规则：
                    1. 第一行必须使用 Conventional Commits 格式。
                    2. type 只能从 feat, fix, refactor, docs, style, test, chore, perf, build, ci, revert 中选择。
                    3. scope 可选；如果没有明确模块，可以省略 scope。
                    4. 标题使用中文，简洁概括主要变更，不超过 72 个字符。
                    5. 如果只有一个很小的变更，只输出第一行。
                    6. 如果有多个关键变更，空一行后补充 2-5 条中文 bullet。
                    7. bullet 必须以 "- " 开头。
                    8. 不输出解释、Markdown 标题、代码块、引号或 "Commit message:" 前缀。
                    9. 不要编造 diff 中不存在的内容。
                    10. 如果 diff 经过裁剪，只根据已提供内容总结。
                    """;
        };
        return """
                你是一个只负责生成 Git commit message 的工具，不是聊天助手。
                请严格根据下面的 Git diff 生成一个%s commit message。

                提交风格：%s

                %s

                最终输出要求：
                - 只输出 commit message 本身。
                - 不要复述 prompt。
                - 不要输出分析过程。
                - 不要输出多个候选版本。

                Git diff:
                %s
                """.formatted(outputLanguage, style, styleRules.trim(), diff).trim();
    }

    private static String buildCustomPrompt(String diff, String language, String commitStyle, String customPromptTemplate) {
        String template = customPromptTemplate == null || customPromptTemplate.isBlank()
                ? """
                请根据下面的 Git diff 生成一个{{language}}提交信息。

                只输出 commit message，不要输出解释。

                Git diff:
                {{diff}}
                """.trim()
                : customPromptTemplate;
        if (!template.contains("{{diff}}")) {
            template = template + "\n\nGit diff:\n{{diff}}";
        }
        return template
                .replace("{{diff}}", diff == null ? "" : diff)
                .replace("{{language}}", language == null ? "" : language)
                .replace("{{commitStyle}}", commitStyle == null ? "" : commitStyle)
                .trim();
    }
}
