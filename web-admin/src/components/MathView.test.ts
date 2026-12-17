import { describe, expect, it } from 'vitest';
import { render } from '@testing-library/react';
import React from 'react';
import katex from 'katex';
import { MathView } from './MathView';

describe('KaTeX math & Markdown rendering engine', () => {
  it('renders inline algebraic polynomials cleanly', () => {
    const html = katex.renderToString('f(x) = x^2 + 2x + 1', { throwOnError: false });
    expect(html).toContain('katex');
    expect(html).toContain('f');
  });

  it('renders definite integrals cleanly', () => {
    const html = katex.renderToString('\\int_{0}^{1} e^x dx', { throwOnError: false });
    expect(html).toContain('katex');
    expect(html).toContain('dx');
  });

  it('does not throw on malformed LaTeX when throwOnError is false', () => {
    const html = katex.renderToString('\\frac{1}{', { throwOnError: false });
    expect(typeof html).toBe('string');
    expect(html.length).toBeGreaterThan(0);
  });

  it('renders Markdown bold alongside \\[...\\] and \\(...\\) KaTeX without leaking raw asterisks or executing scripts', () => {
    const content = 'Ta có\n\\[\ny\'=3x^2-3\n\\]\nChọn **B**. **Vì sao A sai?** Vì \\(y\'>0\\). <script>alert(1)</script>';
    const { container } = render(React.createElement(MathView, { content }));

    expect(container.querySelectorAll('.katex').length).toBeGreaterThanOrEqual(2);
    const strongs = Array.from(container.querySelectorAll('strong')).map(el => el.textContent);
    expect(strongs).toContain('B');
    expect(strongs).toContain('Vì sao A sai?');
    expect(container.textContent).not.toContain('**B**');
    expect(container.querySelector('script')).toBeNull();
  });

  it('renders bold spans wrapping inline KaTeX formulas without leaking raw asterisks', () => {
    const content = '**Đáp án đúng: B. $(-1; 1)$.** Giải thích tiếp.';
    const { container } = render(React.createElement(MathView, { content }));

    const strong = container.querySelector('strong');
    expect(strong).not.toBeNull();
    expect(strong?.querySelector('.katex')).not.toBeNull();
    expect(strong?.textContent).toContain('Đáp án đúng: B.');
    expect(container.textContent).not.toContain('**');
  });
});
