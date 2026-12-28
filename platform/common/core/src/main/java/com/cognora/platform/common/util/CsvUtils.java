package com.cognora.platform.common.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 极简 RFC 4180 CSV 读写工具。
 *
 * <p>支持引号包裹、双引号转义、CRLF/LF 换行、UTF-8 BOM 剥离，
 * 且在写入时防御 Excel 公式注入。提供三种解析入口：</p>
 * <ul>
 *   <li>{@link #parse(String)}：宽松模式，忽略空白行，未闭合引号按延续到文本末尾处理；</li>
 *   <li>{@link #parseStrict(String)}：严格模式，对未闭合引号、非法引号位置与列数不一致
 *       抛出 {@link IllegalArgumentException}；</li>
 *   <li>{@link #parseStrict(String, ColumnPolicy)}：严格校验引号，并按 {@link ColumnPolicy}
 *       决定列数校验策略（例如导入场景允许省略行尾空列）。</li>
 * </ul>
 */
public final class CsvUtils {

    private static final char FORMULA_PREFIX = '\'';

    /**
     * 严格模式下的列数校验策略。
     */
    public enum ColumnPolicy {
        /** 所有非空白行必须与首行列数完全一致。 */
        EXACT,
        /** 允许数据行列数少于首行（视为省略行尾空列），但不得多于首行。 */
        ALLOW_TRAILING_OMISSION
    }

    private CsvUtils() {
    }

    /**
     * 宽松解析 CSV 文本，自动剥离开头的 UTF-8 BOM（U+FEFF）。
     *
     * <p>字段仅在起始位置遇到 {@code "} 时进入引号状态；引号内的 {@code ""}
     * 转义为单个 {@code "}。仅包含单个空白字符串的行（空行或纯空格/制表符）会被跳过。</p>
     *
     * @param content CSV 文本，可为 {@code null}
     * @return 解析后的行列表；输入为空时返回空列表
     */
    public static List<List<String>> parse(String content) {
        return parseInternal(content, false, ColumnPolicy.EXACT);
    }

    /**
     * 严格解析 CSV 文本，校验引号合法性与各行列数一致性（等价于 {@link ColumnPolicy#EXACT}）。
     *
     * <p>除 {@link #parse(String)} 的规则外，以下情况会抛出 {@link IllegalArgumentException}：
     * 未闭合引号、非引号字段中出现引号、引号闭合后紧跟非分隔符字符、数据行列数与首行不一致。</p>
     *
     * @param content CSV 文本，可为 {@code null}
     * @return 解析后的行列表；输入为空时返回空列表
     * @throws IllegalArgumentException CSV 格式不符合 RFC 4180
     */
    public static List<List<String>> parseStrict(String content) {
        return parseInternal(content, true, ColumnPolicy.EXACT);
    }

    /**
     * 严格解析 CSV 文本，并按指定策略校验列数。
     *
     * <p>引号合法性始终严格校验；列数策略由 {@code columnPolicy} 决定，
     * 例如导入文件允许省略行尾空列时可使用 {@link ColumnPolicy#ALLOW_TRAILING_OMISSION}。</p>
     *
     * @param content      CSV 文本，可为 {@code null}
     * @param columnPolicy 列数校验策略，不可为 {@code null}
     * @return 解析后的行列表；输入为空时返回空列表
     * @throws IllegalArgumentException CSV 格式不符合 RFC 4180 或列数不符合策略
     */
    public static List<List<String>> parseStrict(String content, ColumnPolicy columnPolicy) {
        Objects.requireNonNull(columnPolicy, "columnPolicy");
        return parseInternal(content, true, columnPolicy);
    }

    /**
     * 转义 CSV 字段，并防止 Excel 公式注入。
     *
     * <p>对每一行（含多行字段的后续行）首个非空字符为 {@code =}、{@code +}、{@code -}、
     * {@code @} 的内容前置 {@code '}，使其被 Excel 当作文本而非公式；
     * 含逗号、引号或换行时按 RFC 4180 用双引号包裹并转义内部引号。</p>
     *
     * @param value 原始字段值，可为 {@code null}
     * @return 可直接写入 CSV 的安全字段
     */
    public static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String safe = neutralizeFormulas(value);
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private static List<List<String>> parseInternal(String content, boolean strict, ColumnPolicy columnPolicy) {
        List<List<String>> rows = new ArrayList<>();
        if (content == null || content.isEmpty()) {
            return rows;
        }

        int start = content.charAt(0) == '\uFEFF' ? 1 : 0;
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean afterClosingQuote = false;
        int expectedColumns = -1;

        for (int i = start; i < content.length(); i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        afterClosingQuote = true;
                    }
                } else {
                    field.append(c);
                }
            } else if (afterClosingQuote) {
                if (c == ',') {
                    row.add(field.toString());
                    field.setLength(0);
                    afterClosingQuote = false;
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    expectedColumns = finishRow(rows, row, field, strict, columnPolicy, expectedColumns);
                    row = new ArrayList<>();
                    afterClosingQuote = false;
                } else {
                    if (strict) {
                        throw new IllegalArgumentException("引号闭合后出现非法字符: " + c);
                    }
                    afterClosingQuote = false;
                    field.append(c);
                }
            } else if (c == '"' && field.length() == 0) {
                inQuotes = true;
            } else if (c == '"') {
                if (strict) {
                    throw new IllegalArgumentException("非引号字段中出现引号");
                }
                field.append(c);
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                expectedColumns = finishRow(rows, row, field, strict, columnPolicy, expectedColumns);
                row = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (strict && inQuotes) {
            throw new IllegalArgumentException("CSV 引号未闭合");
        }
        finishRow(rows, row, field, strict, columnPolicy, expectedColumns);
        return rows;
    }

    /** 结束当前字段；若整行不是空白行（含纯空格/制表符行）则加入结果，并返回期望列数。 */
    private static int finishRow(List<List<String>> rows, List<String> row, StringBuilder field,
                                 boolean strict, ColumnPolicy columnPolicy, int expectedColumns) {
        row.add(field.toString());
        field.setLength(0);
        if (row.size() == 1 && row.get(0).isBlank()) {
            return expectedColumns;
        }
        if (strict && expectedColumns >= 0) {
            if (columnPolicy == ColumnPolicy.EXACT && row.size() != expectedColumns) {
                throw new IllegalArgumentException(
                        "CSV 列数不一致: 期望 " + expectedColumns + " 列，实际 " + row.size() + " 列");
            }
            if (columnPolicy == ColumnPolicy.ALLOW_TRAILING_OMISSION && row.size() > expectedColumns) {
                throw new IllegalArgumentException(
                        "CSV 列数不一致: 最多 " + expectedColumns + " 列，实际 " + row.size() + " 列");
            }
        }
        rows.add(row);
        if (expectedColumns >= 0) {
            return expectedColumns;
        }
        return strict ? row.size() : expectedColumns;
    }

    /** 逐行检查公式触发字符，跳过行首空白后再判定是否前置单引号。 */
    private static String neutralizeFormulas(String value) {
        StringBuilder result = new StringBuilder(value.length() + 4);
        boolean atLineStart = true;
        boolean lineChecked = false;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (atLineStart && !lineChecked) {
                if (Character.isWhitespace(c)) {
                    result.append(c);
                    continue;
                }
                if (isFormulaTrigger(c)) {
                    result.append(FORMULA_PREFIX);
                }
                lineChecked = true;
            }
            result.append(c);
            atLineStart = c == '\n' || c == '\r';
            if (atLineStart) {
                lineChecked = false;
            }
        }
        return result.toString();
    }

    private static boolean isFormulaTrigger(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@';
    }
}
