package tw.com.c_trec.rtmr.molang;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Molang as Blockbench evaluates it: a port of MolangJS (JannisX11/MolangJS, MIT), the parser Blockbench previews
 * animations with, so an expression gives in game the value it gives in Blockbench. The parse works on the lower-cased
 * text with every whitespace removed, splitting it at the operators the way MolangJS does (its precedence and its quirks
 * included: e.g. {@code math.ease_in_bounce} is the in-out bounce there, so it is here).
 * <p>
 * Supported, as in MolangJS: numbers ({@code 1.5}, {@code -0.2f}), {@code true} / {@code false}, the operators
 * {@code + - * / !}, comparisons, {@code && ||}, {@code ?:} and {@code ? } (binary), {@code ??}, brackets and braces,
 * statements separated by {@code ;}, {@code return}, {@code loop(n, {...})} with {@code break} / {@code continue},
 * assignments to {@code variable.} / {@code temp.} ({@code v.} / {@code t.}), every {@code math.} function of MolangJS
 * (trigonometry in degrees), the queries {@code in_range all any approx_eq}, other queries and query functions through
 * the {@link Scope}, and {@code 'string'} literals in comparisons and query arguments. A division by zero is 0, an
 * unknown name is 0, a broken expression is 0: an expression never throws.
 */
public final class Molang {
    private Molang() {
    }

    // ------------------------------------------------------------------ public API

    /** a parsed expression */
    public abstract static sealed class Node permits Const, Name, Comp, QueryFunction, Allocation, ReturnStatement,
            BreakStatement, ContinueStatement, ScopeNode, Loop, Neg {
        /** whether the value is a constant number (no names, no functions) */
        public boolean isConstant() {
            return false;
        }
    }

    /** a query function given to {@link Scope#lookup} */
    @FunctionalInterface
    public interface Function {
        /** args: Double, or String for a quoted argument (without its quotes) */
        double apply(Object[] args);
    }

    /**
     * The names an expression sees. {@link #lookup} gives a name's value: a Double, a String (another expression, or a
     * quoted string literal like {@code 'diamond'}), a {@link Function}, or null when the scope has none.
     */
    public interface Scope {
        Object lookup(String name);

        /** an assignment ({@code v.x = ...}, {@code t.x = ...}) */
        void assign(String name, double value);

        /** a name nothing has a value for: MolangJS' variableHandler (Blockbench: variable placeholders), null = none */
        default Object fallback(String name, Object[] args) {
            return null;
        }
    }

    /** the parsed form of an expression (cached by the text); never null */
    public static Node parse(String input) {
        if (input == null || input.isEmpty()) return ZERO;
        Node cached = CACHE.get(input);
        if (cached != null) return cached;
        Node n;
        if (input.length() < 9 && isStringNumber(input)) {
            n = new Const(parseNumber(input));
        } else {
            try {
                n = iterateString(WHITESPACE.matcher(input.toLowerCase(Locale.ROOT)).replaceAll(""));
            } catch (RuntimeException e) {
                n = ZERO; // (MolangJS gives 0 for what it cannot read)
            }
        }
        if (CACHE.size() > 4096) CACHE.clear();
        CACHE.put(input, n);
        return n;
    }

    /** a constant number expression's value; NaN if the expression is not a constant */
    public static double constant(Node n) {
        return n instanceof Const c ? c.value : n instanceof Neg g && g.inner instanceof Const c ? (c.value == 0 ? 0.0 : -c.value) : Double.NaN;
    }

    /** an expression negated (the value of -(expr); its assignments still run) */
    public static Node negate(Node n) {
        if (n instanceof Const c) return new Const(c.value == 0 ? 0.0 : -c.value);
        return new Neg(n);
    }

    /** the value of an expression in a scope (MolangJS parse(): NaN and undefined give 0) */
    public static double eval(Node n, Scope scope) {
        if (n instanceof Const c) return c.value;
        Eval evaluator = new Eval(scope);
        Object r = evaluator.exp(n, false);
        return num(r);
    }

    public static double eval(String input, Scope scope) {
        return eval(parse(input), scope);
    }

    /** the long form of a name's v. / q. / t. / c. prefix ("v.x" -> "variable.x") */
    public static String toVariableName(String input) {
        if (input.length() > 1 && input.charAt(1) == '.') {
            switch (input.charAt(0)) {
                case 'q': return "query" + input.substring(1);
                case 'v': return "variable" + input.substring(1);
                case 't': return "temp" + input.substring(1);
                case 'c': return "context" + input.substring(1);
                default: return input;
            }
        }
        return input;
    }

    // ------------------------------------------------------------------ tree

    private static final Const ZERO = new Const(0.0);

    static final class Const extends Node {
        final double value;

        Const(double value) {
            this.value = value;
        }

        @Override
        public boolean isConstant() {
            return true;
        }
    }

    /** a name (variable / query / quoted string): MolangJS keeps these as plain strings */
    static final class Name extends Node {
        final String name;

        Name(String name) {
            this.name = name;
        }
    }

    /** the operation codes of {@link Comp} (MolangJS' Comp operator numbers) */
    private static final class Op {
        static final int ADD = 1;
        static final int SUBTRACT = 2;
        static final int MULTIPLY = 3;
        static final int DIVIDE = 4;
        static final int NOT = 5;
        static final int CONDITIONAL = 10;
        static final int AND = 11;
        static final int OR = 12;
        static final int LESS = 13;
        static final int LESS_OR_EQUAL = 14;
        static final int GREATER = 15;
        static final int GREATER_OR_EQUAL = 16;
        static final int EQUAL = 17;
        static final int NOT_EQUAL = 18;
        static final int NULL_COALESCING = 19;
        static final int ABS = 100;
        static final int SIN = 101;
        static final int COS = 102;
        static final int EXP = 103;
        static final int LN = 104;
        static final int POW = 105;
        static final int SQRT = 106;
        static final int RANDOM = 107;
        static final int CEIL = 108;
        static final int ROUND = 109;
        static final int TRUNC = 110;
        static final int FLOOR = 111;
        static final int MOD = 112;
        static final int MIN = 113;
        static final int MAX = 114;
        static final int CLAMP = 115;
        static final int LERP = 116;
        static final int LERP_ROTATE = 117;
        static final int ASIN = 118;
        static final int ACOS = 119;
        static final int ATAN = 120;
        static final int ATAN2 = 121;
        static final int DIE_ROLL = 122;
        static final int DIE_ROLL_INTEGER = 123;
        static final int HERMITE_BLEND = 124;
        static final int RANDOM_INTEGER = 125;
        static final int MIN_ANGLE = 126;
        static final int SIGN = 127;
        static final int COPY_SIGN = 128;
        static final int INVERSE_LERP = 129;
        /** {@code math.ease_*}: EASING + the curve's index in {@link MolangEasings} */
        static final int EASING = 200;

        private Op() {
        }
    }

    static final class Comp extends Node {
        final int op;
        final Node a, b, c;

        Comp(int op, Object a, Object b, Object c) {
            this.op = op;
            this.a = iterate(a);
            this.b = b == UNDEF ? null : iterate(b);
            this.c = c == UNDEF ? null : iterate(c);
        }

        Comp(int op, Object a, Object b) {
            this(op, a, b, UNDEF);
        }

        Comp(int op, Object a) {
            this(op, a, UNDEF, UNDEF);
        }
    }

    /** a query function call; args are Node or a quoted String */
    static final class QueryFunction extends Node {
        final String query;
        final Object[] args;

        QueryFunction(String query, List<String> args) {
            this.query = query;
            this.args = new Object[args.size()];
            for (int i = 0; i < this.args.length; ++i) {
                String s = args.get(i);
                this.args[i] = s.startsWith("'") && s.endsWith("'") ? s : iterateString(s);
            }
        }
    }

    static final class Allocation extends Node {
        final String name;
        final Node value;

        Allocation(String name, String value) {
            this.value = iterateString(value);
            this.name = toVariableName(name);
        }
    }

    static final class ReturnStatement extends Node {
        final Node value;

        ReturnStatement(String value) {
            this.value = iterateString(value);
        }
    }

    static final class BreakStatement extends Node {
    }

    static final class ContinueStatement extends Node {
    }

    static final class ScopeNode extends Node {
        final List<Node> lines = new ArrayList<>();

        ScopeNode(List<String> lines) {
            for (String line : lines) {
                if (line.isEmpty()) continue;
                Node result = iterateString(line);
                this.lines.add(result);
                if (result instanceof ReturnStatement) break;
            }
        }
    }

    static final class Loop extends Node {
        final Node iterations, body;

        Loop(String iterations, String body) {
            this.iterations = iterateString(iterations);
            this.body = iterateString(body);
        }
    }

    /** -(expr): the inverted keyframe values of Bedrock animation files (Blockbench invertMolang) */
    static final class Neg extends Node {
        final Node inner;

        Neg(Node inner) {
            this.inner = inner;
        }
    }

    private static final Object UNDEF = new Object();
    private static final Map<String, Node> CACHE = new ConcurrentHashMap<>();
    private static final Pattern WHITESPACE = Pattern.compile("\\s");
    private static final Pattern STRING_NUM = Pattern.compile("^-?\\d+(\\.\\d+f?)?$");
    private static final Pattern ALLOCATION = Pattern.compile("^(temp|variable|t|v)\\.\\w+=");
    private static final Pattern NAME_PARTS = Pattern.compile("[a-z0-9._]{2,}");
    private static final Pattern LOGIC = Pattern.compile("[&|<>=]");

    private static boolean isStringNumber(String s) {
        return STRING_NUM.matcher(s).matches();
    }

    private static double parseNumber(String s) {
        return Double.parseDouble(s.endsWith("f") ? s.substring(0, s.length() - 1) : s);
    }

    /** MolangJS Comp's operands: a string is parsed, a number is a number, undefined stays undefined */
    private static Node iterate(Object o) {
        if (o instanceof Node n) return n;
        if (o instanceof String s) return iterateString(s);
        if (o instanceof Number d) return d.doubleValue() == 0.0 ? ZERO : new Const(d.doubleValue());
        return ZERO;
    }

    private static Node iterateString(String s) {
        if (s == null || s.isEmpty()) return ZERO;
        if (s.endsWith(";")) s = s.substring(0, s.length() - 1);
        while (canTrimBrackets(s)) {
            s = s.substring(1, s.length() - 1);
        }
        if (s.isEmpty()) return ZERO;
        if (isStringNumber(s)) return new Const(parseNumber(s));

        List<String> lines = splitStringMultiple(s, ";");
        if (lines != null) return new ScopeNode(lines);

        if (s.startsWith("return")) return new ReturnStatement(s.substring(6));

        switch (s) {
            case "true": return new Const(1.0);
            case "false": return ZERO;
            case "break": return new BreakStatement();
            case "continue": return new ContinueStatement();
            default: break;
        }

        boolean hasEqualSign = s.indexOf('=') != -1;

        if (hasEqualSign && s.length() > 4) {
            Matcher m = ALLOCATION.matcher(s);
            if (m.find()) {
                int end = m.end();
                if (end >= s.length() || s.charAt(end) != '=') {
                    return new Allocation(s.substring(0, end - 1), s.substring(end));
                }
            }
        }

        boolean hasQuestionMark = s.indexOf('?') != -1;

        Node comp = hasQuestionMark ? testOp(s, "??", Op.NULL_COALESCING, false) : null;
        if (comp != null) return comp;

        if (hasQuestionMark) {
            String[] split = splitString(s, "?");
            if (split != null) {
                String[] ab = splitString(split[1], ":");
                if (ab != null) {
                    return new Comp(Op.CONDITIONAL, split[0], ab[0], ab[1]);
                } else {
                    return new Comp(Op.CONDITIONAL, split[0], split[1], 0.0);
                }
            }
        }

        boolean hasLogic = LOGIC.matcher(s).find();
        if (hasLogic) {
            comp = testOp(s, "&&", Op.AND, false);
            if (comp == null) comp = testOp(s, "||", Op.OR, false);
            if (comp == null && hasEqualSign) comp = testOp(s, "==", Op.EQUAL, false);
            if (comp == null && hasEqualSign) comp = testOp(s, "!=", Op.NOT_EQUAL, false);
            if (comp == null && hasEqualSign) comp = testOp(s, "<=", Op.LESS_OR_EQUAL, false);
            if (comp == null) comp = testOp(s, "<", Op.LESS, false);
            if (comp == null && hasEqualSign) comp = testOp(s, ">=", Op.GREATER_OR_EQUAL, false);
            if (comp == null) comp = testOp(s, ">", Op.GREATER, false);
        }
        if (comp == null) comp = testOp(s, "+", Op.ADD, true);
        if (comp == null) comp = testMinus(s);
        if (comp == null) comp = testOp(s, "*", Op.MULTIPLY, false);
        if (comp == null) comp = testOp(s, "/", Op.DIVIDE, true);
        if (comp == null && s.startsWith("!") && s.length() > 1) comp = new Comp(Op.NOT, s.substring(1), 0.0);
        if (comp != null) return comp;

        if (s.startsWith("math.")) {
            if (s.equals("math.pi")) return new Const(Math.PI);
            int begin = s.indexOf('(');
            String operator = begin >= 5 ? s.substring(5, begin) : "";
            String inner = jsSubstr(s, begin + 1, s.length() - begin - 2);
            List<String> params = splitStringMultiple(inner, ",");
            if (params == null) params = List.of(inner);
            int op = MATH_OPS.getOrDefault(operator, -1);
            if (op >= 0) {
                int arity = arity(op);
                Object a = param(params, 0), b = arity >= 2 ? param(params, 1) : UNDEF, c = arity >= 3 ? param(params, 2) : UNDEF;
                return new Comp(op, a, b, c);
            }
        }
        if (s.startsWith("loop(")) {
            String inner = s.substring(5, s.length() - 1);
            List<String> params = splitStringMultiple(inner, ",");
            if (params != null) {
                return new Loop(params.get(0), params.size() > 1 ? params.get(1) : null);
            }
        }

        Matcher m = NAME_PARTS.matcher(s);
        int count = 0, firstLen = 0;
        while (m.find()) {
            if (count == 0) firstLen = m.group().length();
            ++count;
        }
        if (count == 1 && firstLen >= s.length() - 2) {
            return new Name(toVariableName(s));
        } else if (s.indexOf('(') >= 0 && s.charAt(s.length() - 1) == ')') {
            int begin = s.indexOf('(');
            String queryName = toVariableName(s.substring(0, begin));
            String inner = jsSubstr(s, begin + 1, s.length() - begin - 2);
            List<String> params = splitStringMultiple(inner, ",");
            if (params == null) params = List.of(inner);
            return new QueryFunction(queryName, params);
        }
        return ZERO;
    }

    /** the operand count of a math function (the easings, after INVERSE_LERP, take three) */
    private static int arity(int op) {
        switch (op) {
            case Op.RANDOM, Op.POW, Op.MOD, Op.MIN, Op.MAX, Op.ATAN2, Op.RANDOM_INTEGER, Op.COPY_SIGN:
                return 2;
            case Op.CLAMP, Op.LERP, Op.LERP_ROTATE, Op.DIE_ROLL, Op.DIE_ROLL_INTEGER:
                return 3;
            default:
                return op >= Op.INVERSE_LERP ? 3 : 1;
        }
    }

    /** a missing parameter is JS undefined: iterateString(undefined) = 0 */
    private static Object param(List<String> params, int i) {
        return i < params.size() ? params.get(i) : 0.0;
    }

    /** JS String#substr(start, length) */
    private static String jsSubstr(String s, int start, int length) {
        if (start < 0) start = Math.max(0, s.length() + start);
        if (start > s.length()) return "";
        int end = Math.min(s.length(), start + Math.max(0, length));
        return s.substring(start, end);
    }

    private static final Map<String, Integer> MATH_OPS = new ConcurrentHashMap<>();

    static {
        MATH_OPS.put("abs", Op.ABS);
        MATH_OPS.put("sin", Op.SIN);
        MATH_OPS.put("cos", Op.COS);
        MATH_OPS.put("exp", Op.EXP);
        MATH_OPS.put("ln", Op.LN);
        MATH_OPS.put("pow", Op.POW);
        MATH_OPS.put("sqrt", Op.SQRT);
        MATH_OPS.put("random", Op.RANDOM);
        MATH_OPS.put("ceil", Op.CEIL);
        MATH_OPS.put("round", Op.ROUND);
        MATH_OPS.put("trunc", Op.TRUNC);
        MATH_OPS.put("floor", Op.FLOOR);
        MATH_OPS.put("mod", Op.MOD);
        MATH_OPS.put("min", Op.MIN);
        MATH_OPS.put("max", Op.MAX);
        MATH_OPS.put("clamp", Op.CLAMP);
        MATH_OPS.put("lerp", Op.LERP);
        MATH_OPS.put("lerprotate", Op.LERP_ROTATE);
        MATH_OPS.put("asin", Op.ASIN);
        MATH_OPS.put("acos", Op.ACOS);
        MATH_OPS.put("atan", Op.ATAN);
        MATH_OPS.put("atan2", Op.ATAN2);
        MATH_OPS.put("die_roll", Op.DIE_ROLL);
        MATH_OPS.put("die_roll_integer", Op.DIE_ROLL_INTEGER);
        MATH_OPS.put("hermite_blend", Op.HERMITE_BLEND);
        MATH_OPS.put("random_integer", Op.RANDOM_INTEGER);
        MATH_OPS.put("min_angle", Op.MIN_ANGLE);
        MATH_OPS.put("sign", Op.SIGN);
        MATH_OPS.put("copy_sign", Op.COPY_SIGN);
        MATH_OPS.put("inverse_lerp", Op.INVERSE_LERP);
        String[] easings = {"ease_in_quad", "ease_out_quad", "ease_in_out_quad", "ease_in_cubic", "ease_out_cubic",
                "ease_in_out_cubic", "ease_in_quart", "ease_out_quart", "ease_in_out_quart", "ease_in_quint", "ease_out_quint",
                "ease_in_out_quint", "ease_in_sine", "ease_out_sine", "ease_in_out_sine", "ease_in_expo", "ease_out_expo",
                "ease_in_out_expo", "ease_in_circ", "ease_out_circ", "ease_in_out_circ", "ease_in_bounce", "ease_out_bounce",
                "ease_in_out_bounce", "ease_in_back", "ease_out_back", "ease_in_out_back", "ease_in_elastic", "ease_out_elastic",
                "ease_in_out_elastic"};
        for (int i = 0; i < easings.length; ++i) MATH_OPS.put(easings[i], Op.EASING + i);
    }

    private static boolean isOpen(char c) {
        return c == '(' || c == '{';
    }

    private static boolean isClose(char c) {
        return c == ')' || c == '}';
    }

    private static boolean canTrimBrackets(String s) {
        if (s.length() < 2) return false;
        boolean regular = s.charAt(0) == '(' && s.charAt(s.length() - 1) == ')';
        if (regular || (s.charAt(0) == '{' && s.charAt(s.length() - 1) == '}')) {
            if (s.indexOf(regular ? ')' : '}') == s.length() - 1) return true;
            int level = 0;
            for (int i = 0; i < s.length() - 1; ++i) {
                char c = s.charAt(i);
                if (isOpen(c)) level++;
                else if (isClose(c)) level--;
                if (level == 0) return false;
            }
            return true;
        }
        return false;
    }

    private static Node testOp(String s, String op, int operator, boolean inverse) {
        String[] split = inverse ? splitStringReverse(s, op) : splitString(s, op);
        return split != null ? new Comp(operator, split[0], split[1]) : null;
    }

    private static Node testMinus(String s) {
        String[] split = splitStringReverse(s, "-");
        if (split == null) return null;
        return split[0].isEmpty() ? new Comp(Op.SUBTRACT, 0.0, split[1]) : new Comp(Op.SUBTRACT, split[0], split[1]);
    }

    private static boolean matchesAt(String s, int i, String op) {
        return op.charAt(0) == s.charAt(i) && (op.length() == 1 || s.startsWith(op, i));
    }

    private static String[] splitString(String s, String op) {
        if (s.indexOf(op) == -1) return null;
        int level = 0;
        for (int i = 0; i < s.length(); ++i) {
            char c = s.charAt(i);
            if (isOpen(c)) level++;
            else if (isClose(c)) level--;
            else if (level == 0 && matchesAt(s, i, op)) {
                return new String[]{s.substring(0, i), s.substring(i + op.length())};
            }
        }
        return null;
    }

    private static List<String> splitStringMultiple(String s, String op) {
        if (s.indexOf(op) == -1) return null;
        int level = 0;
        List<String> pieces = null;
        int lastSplit = 0;
        for (int i = 0; i < s.length(); ++i) {
            char c = s.charAt(i);
            if (isOpen(c)) level++;
            else if (isClose(c)) level--;
            else if (level == 0 && matchesAt(s, i, op)) {
                if (pieces == null) pieces = new ArrayList<>();
                pieces.add(s.substring(lastSplit, i));
                lastSplit = i + op.length();
                if (s.indexOf(op, lastSplit) == -1) break;
            }
        }
        if (pieces != null && !pieces.isEmpty()) {
            pieces.add(s.substring(lastSplit));
            return pieces;
        }
        return null;
    }

    private static String[] splitStringReverse(String s, String op) {
        if (s.indexOf(op) == -1) return null;
        int level = 0;
        for (int i = s.length() - 1; i >= 0; --i) {
            char c = s.charAt(i);
            if (isOpen(c)) level++;
            else if (isClose(c)) level--;
            else if (level == 0 && matchesAt(s, i, op)
                    && (!op.equals("-") || i == 0 || "+-*/<>=|&?:".indexOf(s.charAt(i - 1)) == -1)) {
                return new String[]{s.substring(0, i), s.substring(i + op.length())};
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ evaluation

    /** JS ToNumber of a result for arithmetic: NaN for strings / undefined */
    private static double num(Object o) {
        if (o instanceof Double d) return d.isNaN() ? 0.0 : d;
        return 0.0;
    }

    private static double raw(Object o) {
        if (o instanceof Double d) return d;
        return 0.0;
    }

    private static boolean truthy(Object o) {
        if (o instanceof Double d) return d != 0.0 && !d.isNaN();
        if (o instanceof String s) return !s.isEmpty();
        return o != null;
    }

    private static final class Eval {
        /** {@link #status}: no statement ends the current scope */
        static final int STATUS_NONE = 0;
        static final int STATUS_RETURN = 1;
        static final int STATUS_BREAK = 2;
        static final int STATUS_CONTINUE = 3;

        final Scope scope;
        int status;
        boolean foundUnassigned;

        Eval(Scope scope) {
            this.scope = scope;
        }

        double number(Node node) {
            return raw(this.exp(node, false));
        }

        boolean compare(Node left, Node right) {
            Object x = left instanceof Name nl && nl.name.startsWith("'") ? nl.name : this.exp(left, true);
            Object y = right instanceof Name nr && nr.name.startsWith("'") ? nr.name : this.exp(right, true);
            if (x instanceof Double dx && y instanceof Double dy) return dx.doubleValue() == dy.doubleValue();
            return x != null && x.equals(y);
        }

        Object lookup(String name) {
            Object value = this.scope.lookup(name);
            if (value == null) value = this.scope.fallback(name, null);
            return value;
        }

        Object exp(Node node, boolean allowStrings) {
            if (node == null) return 0.0;
            if (node instanceof Const c) return c.value;
            if (node instanceof Name n) return this.name(n, allowStrings);
            if (node instanceof Neg g) {
                return -num(this.exp(g.inner, false));
            }
            if (node instanceof Comp c) {
                return this.comp(c);
            }
            if (node instanceof ReturnStatement r) {
                this.status = STATUS_RETURN;
                return this.exp(r.value, false);
            }
            if (node instanceof Allocation a) {
                double value = num(this.exp(a.value, false));
                this.scope.assign(a.name, value);
                return 0.0;
            }
            if (node instanceof QueryFunction q) return this.queryFunction(q);
            if (node instanceof ScopeNode s) {
                this.status = STATUS_NONE;
                Object ret = 0.0;
                for (Node line : s.lines) {
                    ret = this.exp(line, false);
                    if (this.status != STATUS_NONE) break;
                }
                return ret;
            }
            if (node instanceof Loop l) return this.loop(l);
            if (node instanceof BreakStatement) {
                this.status = STATUS_BREAK;
                return 0.0;
            }
            if (node instanceof ContinueStatement) {
                this.status = STATUS_CONTINUE;
                return 0.0;
            }
            return 0.0;
        }

        private Object name(Name n, boolean allowStrings) {
            Object val = this.lookup(n.name);
            if (val instanceof Double) {
                return val;
            } else if (val instanceof String s && !allowStrings) {
                double r = eval(parse(s), this.scope);
                return r;
            } else if (val == null) {
                this.foundUnassigned = true;
                return 0.0;
            } else if (val instanceof Function f) {
                double r = f.apply(new Object[0]);
                return Double.isNaN(r) ? 0.0 : r;
            }
            return val instanceof String s ? (s.isEmpty() ? 0.0 : s) : 0.0;
        }

        private Object queryFunction(QueryFunction q) {
            Object[] args = new Object[q.args.length];
            for (int i = 0; i < args.length; ++i) {
                Object arg = q.args[i];
                args[i] = arg instanceof String s ? s.substring(1, s.length() - 1) : this.exp((Node) arg, true);
            }
            switch (q.query) {
                case "query.in_range": return inRange(args);
                case "query.all": return all(args);
                case "query.any": return any(args);
                case "query.approx_eq": return approxEq(args);
                default: break;
            }
            Object f = this.scope.lookup(q.query);
            if (f instanceof Function fn) {
                double r = fn.apply(args);
                return Double.isNaN(r) ? 0.0 : r;
            }
            Object v = this.scope.fallback(q.query, args);
            if (v instanceof Double d) return d.isNaN() ? 0.0 : d;
            if (v instanceof Function fn) {
                double r = fn.apply(args);
                return Double.isNaN(r) ? 0.0 : r;
            }
            return 0.0;
        }

        private Object loop(Loop l) {
            Object ret = 0.0;
            double iterations = clamp(this.number(l.iterations), 0, 1024);
            for (int i = 0; i < iterations; ++i) {
                Object result = this.exp(l.body, false);
                if (this.status == STATUS_BREAK) {
                    this.status = STATUS_NONE;
                    break;
                }
                if (this.status == STATUS_CONTINUE) {
                    this.status = STATUS_NONE;
                    continue;
                }
                ret = result;
                if (this.status == STATUS_RETURN) break;
            }
            return ret;
        }

        private Object comp(Comp c) {
            switch (c.op) {
                case Op.ADD: return this.number(c.a) + this.number(c.b);
                case Op.SUBTRACT: return this.number(c.a) - this.number(c.b);
                case Op.MULTIPLY: return this.number(c.a) * this.number(c.b);
                case Op.DIVIDE: {
                    double divisor = this.number(c.b);
                    return divisor == 0.0 ? 0.0 : this.number(c.a) / divisor;
                }
                case Op.NOT: return this.number(c.a) == 0.0 ? 1.0 : 0.0;
                case Op.CONDITIONAL: return truthy(this.exp(c.a, false)) ? this.exp(c.b, false) : this.exp(c.c, false);
                case Op.AND: return truthy(this.exp(c.a, false)) && truthy(this.exp(c.b, false)) ? 1.0 : 0.0;
                case Op.OR: return truthy(this.exp(c.a, false)) || truthy(this.exp(c.b, false)) ? 1.0 : 0.0;
                case Op.LESS: return this.number(c.a) < this.number(c.b) ? 1.0 : 0.0;
                case Op.LESS_OR_EQUAL: return this.number(c.a) <= this.number(c.b) ? 1.0 : 0.0;
                case Op.GREATER: return this.number(c.a) > this.number(c.b) ? 1.0 : 0.0;
                case Op.GREATER_OR_EQUAL: return this.number(c.a) >= this.number(c.b) ? 1.0 : 0.0;
                case Op.EQUAL: return this.compare(c.a, c.b) ? 1.0 : 0.0;
                case Op.NOT_EQUAL: return this.compare(c.a, c.b) ? 0.0 : 1.0;
                case Op.NULL_COALESCING: {
                    this.foundUnassigned = false;
                    Object variable = this.exp(c.a, false);
                    return this.foundUnassigned ? this.exp(c.b, false) : variable;
                }
                default:
                    return c.op >= Op.EASING ? this.easing(c) : this.math(c);
            }
        }

        private Object math(Comp c) {
            switch (c.op) {
                case Op.ABS: return Math.abs(this.number(c.a));
                case Op.SIN: return Math.sin(this.number(c.a) * DEG);
                case Op.COS: return Math.cos(this.number(c.a) * DEG);
                case Op.EXP: return Math.exp(this.number(c.a));
                case Op.LN: return Math.log(this.number(c.a));
                case Op.POW: return Math.pow(this.number(c.a), this.number(c.b));
                case Op.SQRT: return Math.sqrt(this.number(c.a));
                case Op.RANDOM: return random(this.number(c.a), this.number(c.b));
                case Op.CEIL: return Math.ceil(this.number(c.a));
                case Op.ROUND: return jsRound(this.number(c.a));
                case Op.TRUNC: return trunc(this.number(c.a));
                case Op.FLOOR: return Math.floor(this.number(c.a));
                case Op.MOD: return this.number(c.a) % this.number(c.b);
                case Op.MIN: return jsMin(this.number(c.a), this.number(c.b));
                case Op.MAX: return jsMax(this.number(c.a), this.number(c.b));
                case Op.CLAMP: return clamp(this.number(c.a), this.number(c.b), this.number(c.c));
                case Op.LERP: return lerp(this.number(c.a), this.number(c.b), this.number(c.c));
                case Op.LERP_ROTATE: return lerpRotate(this.number(c.a), this.number(c.b), this.number(c.c));
                case Op.ASIN: return Math.asin(this.number(c.a)) / DEG;
                case Op.ACOS: return Math.acos(this.number(c.a)) / DEG;
                case Op.ATAN: return Math.atan(this.number(c.a)) / DEG;
                case Op.ATAN2: return Math.atan2(this.number(c.a), this.number(c.b)) / DEG;
                case Op.DIE_ROLL: return dieRoll(this.number(c.a), this.number(c.b), this.number(c.c), false);
                case Op.DIE_ROLL_INTEGER: return dieRoll(this.number(c.a), this.number(c.b), this.number(c.c), true);
                case Op.HERMITE_BLEND: {
                    double x = this.number(c.a);
                    return 3 * (x * x) - 2 * (x * x * x);
                }
                case Op.RANDOM_INTEGER: return randomInt(this.number(c.a), this.number(c.b));
                case Op.MIN_ANGLE: return minAngle(this.number(c.a));
                case Op.SIGN: return Math.signum(this.number(c.a));
                case Op.COPY_SIGN: return Math.abs(this.number(c.a)) * Math.signum(this.number(c.b));
                case Op.INVERSE_LERP: return inverseLerp(this.number(c.a), this.number(c.b), this.number(c.c));
                default: return 0.0;
            }
        }

        private Object easing(Comp c) {
            double start = this.number(c.a), end = this.number(c.b), value = this.number(c.c);
            return lerp(start, end, MolangEasings.ease(c.op - Op.EASING, value));
        }
    }

    private static final double DEG = Math.PI / 180.0;

    private static double jsRound(double x) {
        return Double.isNaN(x) || Double.isInfinite(x) ? x : Math.floor(x + 0.5);
    }

    private static double trunc(double x) {
        return x < 0 ? Math.ceil(x) : Math.floor(x);
    }

    private static double jsMin(double a, double b) {
        return Double.isNaN(a) || Double.isNaN(b) ? Double.NaN : Math.min(a, b);
    }

    private static double jsMax(double a, double b) {
        return Double.isNaN(a) || Double.isNaN(b) ? Double.NaN : Math.max(a, b);
    }

    static double clamp(double number, double min, double max) {
        if (Double.isNaN(number)) return 0.0;
        if (number > max) number = max;
        if (number < min) number = min;
        return number;
    }

    static double lerp(double start, double end, double t) {
        return start + (end - start) * t;
    }

    private static double inverseLerp(double start, double end, double value) {
        return (value - start) / (end - start);
    }

    private static double radify(double n) {
        return (((n + 180) % 360) + 180) % 360;
    }

    private static double lerpRotate(double start, double end, double t) {
        double a = radify(start), b = radify(end);
        if (a > b) {
            double s = a;
            a = b;
            b = s;
        }
        double diff = b - a;
        if (diff > 180) {
            return radify(b + t * (360 - diff));
        }
        return a + t * diff;
    }

    private static double minAngle(double value) {
        double floor = Math.max(4, 4 + jsRound(value / -360)) * 2 + 1;
        return ((value + 180 * floor) % 360) - 180;
    }

    private static double random(double a, double b) {
        return a + ThreadLocalRandom.current().nextDouble() * (b - a);
    }

    private static double randomInt(double a, double b) {
        a = Math.ceil(a);
        b = Math.floor(b);
        return a + Math.floor(ThreadLocalRandom.current().nextDouble() * (b - a + 1));
    }

    private static double dieRoll(double num, double low, double high, boolean integer) {
        num = clamp(num, 0, 1e9);
        double sum = 0;
        for (int i = 0; i < num; ++i) {
            sum += integer ? randomInt(low, high) : random(low, high);
        }
        return sum;
    }

    private static double inRange(Object[] args) {
        if (args.length < 3) return 0.0;
        double v = raw(args[0]), min = raw(args[1]), max = raw(args[2]);
        return v <= max && v >= min ? 1.0 : 0.0;
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Double x && b instanceof Double y) return x.doubleValue() == y.doubleValue();
        return a != null && a.equals(b);
    }

    private static double all(Object[] args) {
        if (args.length == 0) return 1.0;
        for (int i = 1; i < args.length; ++i) {
            if (!same(args[i], args[0])) return 0.0;
        }
        return 1.0;
    }

    private static double any(Object[] args) {
        if (args.length == 0) return 0.0;
        for (int i = 1; i < args.length; ++i) {
            if (same(args[i], args[0])) return 1.0;
        }
        return 0.0;
    }

    private static double approxEq(Object[] args) {
        if (args.length == 0) return 1.0;
        double v = raw(args[0]);
        for (int i = 1; i < args.length; ++i) {
            if (Math.abs(v - raw(args[i])) > 0.0000001) return 0.0;
        }
        return 1.0;
    }
}
