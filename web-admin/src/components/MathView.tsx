import React from 'react';
import katex from 'katex';

interface MathViewProps {
  content?: string;
  className?: string;
}

const MATH_PLACEHOLDER_PREFIX = '\uE000VSAT_MATH_';
const MATH_PLACEHOLDER_SUFFIX = '\uE001';

function renderMathToken(part: string, key: string): React.ReactNode {
  if (part.startsWith('$$') && part.endsWith('$$')) {
    const formula = part.slice(2, -2).trim();
    try {
      const html = katex.renderToString(formula, { displayMode: true, throwOnError: false, trust: false });
      return <span key={key} dangerouslySetInnerHTML={{ __html: html }} className="my-1 block" />;
    } catch {
      return <span key={key} className="font-mono text-amber-600">{part}</span>;
    }
  }
  if (part.startsWith('\\[') && part.endsWith('\\]')) {
    const formula = part.slice(2, -2).trim();
    try {
      const html = katex.renderToString(formula, { displayMode: true, throwOnError: false, trust: false });
      return <span key={key} dangerouslySetInnerHTML={{ __html: html }} className="my-1 block" />;
    } catch {
      return <span key={key} className="font-mono text-amber-600">{part}</span>;
    }
  }
  if (part.startsWith('$') && part.endsWith('$')) {
    const formula = part.slice(1, -1).trim();
    try {
      const html = katex.renderToString(formula, { displayMode: false, throwOnError: false, trust: false });
      return <span key={key} dangerouslySetInnerHTML={{ __html: html }} />;
    } catch {
      return <span key={key} className="font-mono text-amber-600">{part}</span>;
    }
  }
  if (part.startsWith('\\(') && part.endsWith('\\)')) {
    const formula = part.slice(2, -2).trim();
    try {
      const html = katex.renderToString(formula, { displayMode: false, throwOnError: false, trust: false });
      return <span key={key} dangerouslySetInnerHTML={{ __html: html }} />;
    } catch {
      return <span key={key} className="font-mono text-amber-600">{part}</span>;
    }
  }
  return <React.Fragment key={key}>{part}</React.Fragment>;
}

function expandMathPlaceholders(text: string, mathBlocks: string[], keyPrefix: string): React.ReactNode[] {
  const placeholderRegex = /(\uE000VSAT_MATH_\d+\uE001)/g;
  const segments = text.split(placeholderRegex);
  return segments.map((seg, idx) => {
    if (!seg) return null;
    if (seg.startsWith(MATH_PLACEHOLDER_PREFIX) && seg.endsWith(MATH_PLACEHOLDER_SUFFIX)) {
      const blockIdx = parseInt(seg.slice(MATH_PLACEHOLDER_PREFIX.length, -MATH_PLACEHOLDER_SUFFIX.length), 10);
      const rawMath = mathBlocks[blockIdx];
      if (rawMath !== undefined) {
        return renderMathToken(rawMath, `${keyPrefix}-m-${idx}`);
      }
    }
    return <React.Fragment key={`${keyPrefix}-s-${idx}`}>{seg}</React.Fragment>;
  });
}

function renderInlineMarkdown(text: string, mathBlocks: string[], keyPrefix: string): React.ReactNode[] {
  const tokens = text.split(/(\*\*[^*]+?\*\*|\*[^*\n]+?\*)/g);
  return tokens.map((token, idx) => {
    if (!token) return null;
    if (token.startsWith('**') && token.endsWith('**') && token.length > 4) {
      return (
        <strong key={`${keyPrefix}-b-${idx}`} className="font-bold text-on-surface">
          {expandMathPlaceholders(token.slice(2, -2), mathBlocks, `${keyPrefix}-b-${idx}`)}
        </strong>
      );
    }
    if (token.startsWith('*') && token.endsWith('*') && token.length > 2) {
      return (
        <em key={`${keyPrefix}-i-${idx}`} className="italic">
          {expandMathPlaceholders(token.slice(1, -1), mathBlocks, `${keyPrefix}-i-${idx}`)}
        </em>
      );
    }
    return (
      <React.Fragment key={`${keyPrefix}-t-${idx}`}>
        {expandMathPlaceholders(token, mathBlocks, `${keyPrefix}-t-${idx}`)}
      </React.Fragment>
    );
  });
}

function renderTextWithMarkdownLines(text: string, mathBlocks: string[], keyPrefix: string): React.ReactNode {
  const lines = text.split('\n');
  if (lines.length === 1) {
    return <span key={keyPrefix}>{renderInlineMarkdown(text, mathBlocks, keyPrefix)}</span>;
  }
  return (
    <span key={keyPrefix}>
      {lines.map((line, idx) => {
        const trimmed = line.trimStart();
        const isBullet = /^[-*]\s+/.test(trimmed);
        const isHeading = /^#{1,4}\s+/.test(trimmed);
        let node: React.ReactNode;
        if (isHeading) {
          const clean = trimmed.replace(/^#{1,4}\s+/, '');
          node = (
            <strong className="font-bold text-primary">
              {renderInlineMarkdown(clean, mathBlocks, `${keyPrefix}-h-${idx}`)}
            </strong>
          );
        } else if (isBullet) {
          const clean = trimmed.replace(/^[-*]\s+/, '');
          node = (
            <span className="inline-block pl-2">
              <span className="text-primary font-bold mr-1">•</span>
              {renderInlineMarkdown(clean, mathBlocks, `${keyPrefix}-li-${idx}`)}
            </span>
          );
        } else {
          node = renderInlineMarkdown(line, mathBlocks, `${keyPrefix}-ln-${idx}`);
        }
        return (
          <React.Fragment key={`${keyPrefix}-row-${idx}`}>
            {idx > 0 && <br />}
            {node}
          </React.Fragment>
        );
      })}
    </span>
  );
}

export const MathView: React.FC<MathViewProps> = ({ content = '', className = '' }) => {
  if (!content) return null;

  // Protect $$...$$, $...$, \[...], \(...\) with PUA placeholders before Markdown parsing
  // so bold/italic spans like **Đáp án đúng: B. $(-1; 1)$.** wrap math tokens cleanly.
  const mathRegex = /(\$\$[\s\S]*?\$\$|\$[^$\n]+?\$|\\\[[\s\S]*?\\\]|\\\([\s\S]*?\\\))/g;
  const mathBlocks: string[] = [];
  const protectedContent = content.replace(mathRegex, (match) => {
    const idx = mathBlocks.length;
    mathBlocks.push(match);
    return `${MATH_PLACEHOLDER_PREFIX}${idx}${MATH_PLACEHOLDER_SUFFIX}`;
  });

  return (
    <span className={className}>
      {renderTextWithMarkdownLines(protectedContent, mathBlocks, 'mv')}
    </span>
  );
};
