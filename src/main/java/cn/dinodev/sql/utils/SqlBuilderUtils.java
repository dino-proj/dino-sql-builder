// Copyright 2025 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.utils;

import java.util.regex.Pattern;


/**
 * SQL 构建工具接口。
 * <p>
 * 提供 SQL 片段拼接等通用工具方法。
 * 
 * @author Cody Lu
 * @since 2025-10-07
 */
public final class SqlBuilderUtils {

  /**
   * LIKE 转义字符。选用 {@code !} 是因为它在 MySQL / PostgreSQL 字符串字面量中都无需转义。
   */
  public static final char LIKE_ESCAPE_CHAR = '!';

  /**
   * 追加在 LIKE 表达式后的 ESCAPE 子句。
   */
  public static final String LIKE_ESCAPE_CLAUSE = " ESCAPE '!'";

  private static final Pattern IDENTIFIER = Pattern
      .compile("(?:[A-Za-z_][A-Za-z0-9_$]*|\"[^\"]+\"|`[^`]+`)(?:\\.(?:[A-Za-z_][A-Za-z0-9_$]*|\"[^\"]+\"|`[^`]+`))*");

  /**
   * 私有构造函数，防止实例化工具类。
   */
  private SqlBuilderUtils() {
    throw new UnsupportedOperationException("Utility class cannot be instantiated");
  }

  /**
   * 转义 LIKE 通配符（{@code %}、{@code _}）及转义字符本身。
   *
   * @param value 原始值
   * @return 转义后的值；若无需转义则返回原值
   */
  public static String escapeLike(final String value) {
    if (value == null || !needsLikeEscape(value)) {
      return value;
    }
    final StringBuilder sb = new StringBuilder(value.length() + 8);
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      if (c == '%' || c == '_' || c == LIKE_ESCAPE_CHAR) {
        sb.append(LIKE_ESCAPE_CHAR);
      }
      sb.append(c);
    }
    return sb.toString();
  }

  /**
   * 判断值中是否包含需要转义的 LIKE 特殊字符。
   *
   * @param value 原始值
   * @return 包含 {@code %}、{@code _} 或转义字符时返回 true
   */
  public static boolean needsLikeEscape(final String value) {
    if (value == null) {
      return false;
    }
    for (int i = 0; i < value.length(); i++) {
      final char c = value.charAt(i);
      if (c == '%' || c == '_' || c == LIKE_ESCAPE_CHAR) {
        return true;
      }
    }
    return false;
  }

  /**
   * 判断字符串是否为简单标识符（可带点号限定，如 {@code t.user_name}）；每一段也可以是整段加引号的标识符
   * （如 {@code "order"}、{@code `order`}，引号内不能再包含同种引号），用于保留字列名。
   *
   * @param name 待检查的名称
   * @return 是简单标识符时返回 true
   */
  public static boolean isSimpleIdentifier(final String name) {
    return name != null && IDENTIFIER.matcher(name).matches();
  }

  /**
   * 校验并返回简单标识符，加引号的段只能使用指定的引号字符（如 MySQL 的 {@code `}）。
   *
   * @param name 待校验的名称
   * @param quote 方言的标识符引号
   * @return 原名称
   * @throws IllegalArgumentException 名称不是简单标识符时抛出
   */
  public static String requireIdentifier(final String name, final char quote) {
    final boolean ok = isSimpleIdentifier(name)
        && (name.indexOf(quote == '`' ? '"' : '`') < 0);
    if (!ok) {
      throw new IllegalArgumentException("Invalid SQL identifier: " + name);
    }
    return name;
  }

  /**
   * 校验并返回简单标识符（接受 {@code "} 与 {@code `} 两种引号段）。
   *
   * @param name 待校验的名称
   * @return 原名称
   * @throws IllegalArgumentException 名称不是简单标识符时抛出
   */
  public static String requireIdentifier(final String name) {
    if (!isSimpleIdentifier(name)) {
      throw new IllegalArgumentException("Invalid SQL identifier: " + name);
    }
    return name;
  }

  /**
   * 统计 SQL 片段中 {@code ?} 占位符的数量。忽略单引号字面量中的问号，{@code ??}（JDBC 对字面问号的转义）不计数。
   *
   * @param sql SQL 片段
   * @return 占位符数量
   */
  public static int countPlaceholders(final CharSequence sql) {
    if (sql == null) {
      return 0;
    }
    int count = 0;
    boolean inLiteral = false;
    for (int i = 0; i < sql.length(); i++) {
      final char c = sql.charAt(i);
      if (c == '\'') {
        inLiteral = !inLiteral;
      } else if (c == '?' && !inLiteral) {
        if (i + 1 < sql.length() && sql.charAt(i + 1) == '?') {
          i++;
        } else {
          count++;
        }
      }
    }
    return count;
  }

  /**
   * 为标识符加引号。按点号拆分后分别加引号，已加引号的部分与 {@code *} 保持不变，内嵌引号字符会被双写转义。
   * <pre>{@code
   * quoteIdentifier("t.user", '"')   // "t"."user"
   * quoteIdentifier("a\"b", '"')    // "a""b"
   * quoteIdentifier("t.*", '`')      // `t`.*
   * }</pre>
   *
   * @param name 标识符
   * @param quote 引号字符
   * @return 加引号后的标识符
   */
  public static String quoteIdentifier(final String name, final char quote) {
    if (name == null || name.isEmpty()) {
      return name;
    }
    final StringBuilder sb = new StringBuilder(name.length() + 4);
    final StringBuilder part = new StringBuilder();
    boolean inQuote = false;
    for (int i = 0; i < name.length(); i++) {
      final char c = name.charAt(i);
      if (c == quote) {
        inQuote = !inQuote;
        part.append(c);
      } else if (c == '.' && !inQuote) {
        appendQuotedPart(sb, part.toString(), quote);
        sb.append('.');
        part.setLength(0);
      } else {
        part.append(c);
      }
    }
    appendQuotedPart(sb, part.toString(), quote);
    return sb.toString();
  }

  private static void appendQuotedPart(final StringBuilder sb, final String part, final char quote) {
    if ("*".equals(part)) {
      sb.append(part);
      return;
    }
    if (part.length() >= 2 && part.charAt(0) == quote && part.charAt(part.length() - 1) == quote) {
      sb.append(part);
      return;
    }
    final String q = String.valueOf(quote);
    sb.append(quote).append(part.replace(q, q + q)).append(quote);
  }

  /**
   * 转义 SQL 字符串字面量中的单引号（{@code '} → {@code ''}）。
   *
   * @param value 原始值
   * @return 转义后的值
   */
  public static String escapeStringLiteral(final String value) {
    return value == null ? null : value.replace("'", "''");
  }
}
