package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import jp.ngt.ngtlib.renderer.model.MqoModel;

/**
 * port (load-time optimization): regex-free equivalents of the per-line regular expressions of the polygon model
 * parsers (MQO parsing was ~half of the model construction CPU, mostly java.util.regex). Each method returns exactly
 * what the regular expression it replaces returns, for every input (tools/ParseTextCheck.java compares them on all
 * lines of the pack models and on random strings).
 */
public final class ParseText {
    private ParseText() {
    }

    /** {@code \s} of java.util.regex without UNICODE_CHARACTER_CLASS: [ \t\n\x0B\f\r] */
    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\f' || c == '\r';
    }

    /** line terminators that {@code .} does not match (no DOTALL, no UNIX_LINES) */
    private static boolean isLineTerminator(char c) {
        return c == '\n' || c == '\r' || c == (char) 0x0085 || c == (char) 0x2028 || c == (char) 0x2029;
    }

    /** {@code Pattern.compile("\\s+").matcher(s).replaceAll(" ")} */
    public static String collapseSpaces(String s) {
        int n = s.length();
        int i = 0;
        for (; i < n; ++i) {
            char c = s.charAt(i);
            if (isSpace(c) && (c != ' ' || (i + 1 < n && isSpace(s.charAt(i + 1))))) {
                break;
            }
        }
        if (i == n) {
            return s; // every run of spaces is already one ' '
        }
        StringBuilder sb = new StringBuilder(n);
        sb.append(s, 0, i);
        while (i < n) {
            char c = s.charAt(i);
            if (isSpace(c)) {
                sb.append(' ');
                ++i;
                while (i < n && isSpace(s.charAt(i))) {
                    ++i;
                }
            } else {
                sb.append(c);
                ++i;
            }
        }
        return sb.toString();
    }

    /**
     * {@code collapseSpaces(s).trim()}: trim removes the leading / trailing chars &lt;= ' ', and every \s char is one,
     * so it is the collapsed part between the first and the last char &gt; ' ' of {@code s} (no run of spaces crosses
     * those two chars). MQO lines are indented with tabs; this way most lines become one substring.
     */
    public static String collapseSpacesTrim(String s) {
        int n = s.length();
        int st = 0;
        while (st < n && s.charAt(st) <= ' ') {
            ++st;
        }
        int en = n;
        while (en > st && s.charAt(en - 1) <= ' ') {
            --en;
        }
        return collapseSpaces(st == 0 && en == n ? s : s.substring(st, en));
    }

    /**
     * Group 1 of the first match of {@code Pattern.quote(prefix) + "(.+?)" + Pattern.quote(close)} found by
     * Matcher.find, or "" when there is none (MqoModel.getMatchedString catches the IllegalStateException).
     */
    public static String lazyGroup(String line, String prefix, char close) {
        int n = line.length();
        int from = 0;
        while (true) {
            int s = line.indexOf(prefix, from);
            if (s < 0) {
                return "";
            }
            int g = s + prefix.length();
            if (g < n && !isLineTerminator(line.charAt(g))) {
                // ".+?" takes at least one character (which may itself be the closing one)
                for (int j = g + 1; j < n; ++j) {
                    char c = line.charAt(j);
                    if (c == close) {
                        return line.substring(g, j);
                    }
                    if (isLineTerminator(c)) {
                        break;
                    }
                }
            }
            from = s + 1;
        }
    }
}
