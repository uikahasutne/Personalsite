export type DemoMode = 'full' | 'plain' | 'code' | 'math' | 'mermaid';

export const FULL_SOURCE = `# 你好，世界！

欢迎来到 **MarkdownReader** 接入示例。这篇文章用于验证标题锚点、代码高亮与复制、公式、图表和图片预览。

## 快速开始

1. 引入 \`@blog/markdown\`
2. 传入 \`source\` 与 \`locale\`
3. 监听 \`toc\` 生成目录

> 所有内容都会先经过安全过滤：原始 HTML 不会执行，危险链接不会生成锚点。

## 代码示例

\`\`\`ts
interface Article {
  id: string;
  title: string;
  tags: string[];
}

export function readingMinutes(markdown: string): number {
  const han = markdown.match(/[\\u4e00-\\u9fff]/g)?.length ?? 0;
  // 中文约 300 字/分钟
  return Math.max(1, Math.round(han / 300));
}
\`\`\`

\`\`\`python
def greet(name: str) -> str:
    return f"你好，{name}！"
\`\`\`

## 数学公式

行内公式 $e^{i\\pi} + 1 = 0$ 与块级公式：

$$
\\int_0^1 x^2 \\, dx = \\frac{1}{3}
$$

## Mermaid 图表

\`\`\`mermaid
flowchart LR
  A[读取 Markdown] --> B[安全解析]
  B --> C[懒加载高亮与公式]
  B --> D[隔离渲染图表]
  C --> E[阅读]
  D --> E
\`\`\`

## 图片预览

![紫暮海边示例插画](/demo-landscape.svg "示例插画")

## 表格与链接

| 功能 | 实现 |
| --- | --- |
| 标题锚点 | 稳定去重 |
| 代码复制 | 保留原文 |
| 预览模式 | 不加载外部资源 |

更多内容见 [内部示例](/articles/hello-world) 或 [外部链接](https://example.com/blog)。

## 重复标题

### 小结

### 小结

### 小结
`;

export const PLAIN_SOURCE = `# 纯文本示例

只有标题、段落、列表和链接，不应加载代码高亮、公式或图表运行库。

## 链接

- [内部链接](/articles/plain)
- [外部链接](https://example.com/)

## 段落

这是用于懒加载验证的纯 Markdown 内容。
`;

export const CODE_SOURCE = `# 代码懒加载

\`\`\`ts
export const answer: number = 42;
\`\`\`

\`\`\`ts
const label = '仅代码内容';
\`\`\`
`;

export const MATH_SOURCE = `# 公式懒加载

行内 $a^2 + b^2 = c^2$ 与块级：

$$
\\sum_{k=1}^{n} k = \\frac{n(n+1)}{2}
$$
`;

export const MERMAID_SOURCE = `# 图表懒加载

\`\`\`mermaid
flowchart TD
  A[开始] --> B[加载 Mermaid]
  B --> C[隔离渲染]
\`\`\`
`;

export const SAMPLES: Record<DemoMode, string> = {
  full: FULL_SOURCE,
  plain: PLAIN_SOURCE,
  code: CODE_SOURCE,
  math: MATH_SOURCE,
  mermaid: MERMAID_SOURCE,
};

export const DEMO_MODES: DemoMode[] = ['full', 'plain', 'code', 'math', 'mermaid'];
