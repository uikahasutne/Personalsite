export const MAX_MATH_LENGTH = 4000;

export type MathFailureReason = 'too-large' | 'invalid';

export class MathRenderError extends Error {
  readonly reason: MathFailureReason;

  constructor(reason: MathFailureReason, message?: string) {
    super(message ?? `math-${reason}`);
    this.name = 'MathRenderError';
    this.reason = reason;
  }
}

type KatexModule = typeof import('katex');

const TRUST_COMMAND_RE =
  /^(?:href|url|includegraphics|htmlClass|htmlId|htmlStyle|htmlData)(?![A-Za-z])/;

/**
 * KaTeX commands that need `trust: true` are refused up front so we can show
 * readable source instead of KaTeX's red inline error, and so no code path can
 * ever treat them as trusted. Escaped backslashes (`\\href`) are not commands.
 */
function containsTrustCommand(formula: string): boolean {
  const runs = /\\+/g;
  let match: RegExpExecArray | null;
  while ((match = runs.exec(formula)) !== null) {
    if (match[0].length % 2 === 0) continue;
    const rest = formula.slice(match.index + match[0].length);
    if (TRUST_COMMAND_RE.test(rest)) return true;
  }
  return false;
}

let katexPromise: Promise<KatexModule> | null = null;

/**
 * Lazily load KaTeX (and its stylesheet/fonts) only when a document actually
 * contains math. The import is shared by every mounted reader.
 */
export function loadKatex(): Promise<KatexModule> {
  if (!katexPromise) {
    katexPromise = (async () => {
      const [, katex] = await Promise.all([
        import('katex/dist/katex.min.css').catch(() => undefined),
        import('katex'),
      ]);
      return katex;
    })().catch((error: unknown) => {
      katexPromise = null;
      throw error;
    });
  }
  return katexPromise;
}

/**
 * Render a formula to trusted KaTeX HTML. `trust: false` disables \href, \url,
 * \includegraphics, \htmlClass and similar commands that could inject links or
 * attributes. Errors (including oversized input) throw so the component can
 * fall back to readable source.
 */
export async function renderMathToString(formula: string, display: boolean): Promise<string> {
  if (formula.length > MAX_MATH_LENGTH) {
    throw new MathRenderError('too-large');
  }
  if (containsTrustCommand(formula)) {
    throw new MathRenderError('invalid', 'untrusted command');
  }
  const katex = await loadKatex();
  try {
    return katex.default.renderToString(formula, {
      displayMode: display,
      throwOnError: true,
      strict: 'ignore',
      trust: false,
      maxExpand: 1000,
      maxSize: 20,
      output: 'htmlAndMathml',
    });
  } catch (error: unknown) {
    throw new MathRenderError('invalid', error instanceof Error ? error.message : undefined);
  }
}
