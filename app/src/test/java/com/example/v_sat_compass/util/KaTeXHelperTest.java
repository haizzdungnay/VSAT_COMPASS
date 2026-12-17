package com.example.v_sat_compass.util;

import org.junit.Test;

import static org.junit.Assert.*;

public class KaTeXHelperTest {

    @Test
    public void containsMath_detectsLatexDelimiters() {
        assertTrue(KaTeXHelper.containsMath("Tính giá trị của $f(x) = x^2 + 1$"));
        assertTrue(KaTeXHelper.containsMath("Giải phương trình $$\\int_0^1 x dx$$"));
        assertTrue(KaTeXHelper.containsMath("Hàm số \\[y = \\sqrt{x}\\] liên tục"));
        assertTrue(KaTeXHelper.containsMath("Cho biểu thức \\(a + b\\)"));
        assertTrue(KaTeXHelper.containsMath("Tính \\frac{1}{2} + 3"));
        assertFalse(KaTeXHelper.containsMath("Câu hỏi văn học không có công thức toán"));
        assertFalse(KaTeXHelper.containsMath(null));
        assertFalse(KaTeXHelper.containsMath(""));
    }

    @Test
    public void escapeForHtml_escapesCharactersAndLineBreaks() {
        String input = "x < 5 & y > 2\nLine 2";
        String escaped = KaTeXHelper.escapeForHtml(input);
        assertEquals("x &lt; 5 &amp; y &gt; 2<br>Line 2", escaped);
    }

    @Test
    public void buildKaTeXHtml_embedsAssetsAndContent() {
        String html = KaTeXHelper.buildKaTeXHtml("f(x) = $x^2$");
        assertTrue(html.contains("file:///android_asset/katex/katex.min.css"));
        assertTrue(html.contains("file:///android_asset/katex/katex.min.js"));
        assertTrue(html.contains("file:///android_asset/katex/auto-render.min.js"));
        assertTrue(html.contains("f(x) = $x^2$"));
    }

    @Test
    public void containsMath_handlesExplanationFormulas() {
        assertTrue(KaTeXHelper.containsMath("Lời giải: Đặt $t = \\sqrt{x^2 + 1}$, suy ra $dt = \\frac{x}{\\sqrt{x^2+1}}dx$."));
        assertFalse(KaTeXHelper.containsMath("Sau tính từ sở hữu 'Her' cần danh từ"));
    }

    @Test
    public void buildKaTeXHtml_switchesTextColorForLightAndDarkMode() {
        String lightHtml = KaTeXHelper.buildKaTeXHtml("$x^2 + 1$", false);
        assertTrue(lightHtml.contains("color: " + KaTeXHelper.LIGHT_TEXT_HEX));
        assertTrue(lightHtml.contains("@media (prefers-color-scheme: dark)"));
        assertTrue(lightHtml.contains("background: transparent"));

        String darkHtml = KaTeXHelper.buildKaTeXHtml("$x^2 + 1$", true);
        assertTrue(darkHtml.contains("color: " + KaTeXHelper.DARK_TEXT_HEX));
        assertTrue(darkHtml.contains("background: transparent"));
        assertFalse(darkHtml.contains("color: " + KaTeXHelper.LIGHT_TEXT_HEX));
    }

    @Test
    public void buildKaTeXHtml_disablesUntrustedLatexAndEscapesScriptTags() {
        String html = KaTeXHelper.buildKaTeXHtml("<script>alert(\"xss\")</script> $x^2$", false);
        assertTrue(html.contains("trust: false"));
        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt;"));
    }

    @Test
    public void buildKaTeXHtml_preservesMultilineDisplayMathAndFormatsMarkdownBold() {
        String input = "Ta có\n\\[\ny'=3x^2-3\n\\]\nChọn **B**. **Vì sao A sai?**\n- **a) Đúng.** Vì $x < y$.";
        String html = KaTeXHelper.buildKaTeXHtml(input, false);
        assertTrue(html.contains("\\[\ny'=3x^2-3\n\\]"));
        assertFalse(html.contains("\\[<br>"));
        assertTrue(html.contains("<strong>B</strong>"));
        assertTrue(html.contains("<strong>Vì sao A sai?</strong>"));
        assertTrue(html.contains("<strong>a) Đúng.</strong>"));
        assertTrue(html.contains("$x &lt; y$"));
        assertFalse(html.contains("**B**"));
    }

    @Test
    public void buildKaTeXHtml_rendersBoldWrappingInlineMathWithoutLeakingAsterisks() {
        String input = "**Đáp án đúng: B. $(-1; 1)$.** Giải thích tiếp.";
        String html = KaTeXHelper.buildKaTeXHtml(input, false);
        assertTrue(html.contains("<strong>Đáp án đúng: B. $(-1; 1)$.</strong>"));
        assertFalse(html.contains("**"));
    }
}