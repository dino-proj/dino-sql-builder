// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql;

/**
 * SQL 条件操作符。
 * <p>
 * 用于 {@code where(column, Oper, value)}、{@code having(aggregate, Oper, value)} 与 {@code some(...)}。
 * 正则操作符的实际语法由方言决定（MySQL {@code REGEXP}，PostgreSQL {@code ~}）。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public enum Oper {
  /** {@code =}，值为 null 时转换为 IS NULL */
  EQ("=", "%s = ?"),
  /** {@code >} */
  GT(">", "%s > ?"),
  /** {@code <} */
  LT("<", "%s < ?"),
  /** {@code <>}，值为 null 时转换为 IS NOT NULL */
  NE("<>", "%s <> ?"),
  /** {@code >=} */
  GTE(">=", "%s >= ?"),
  /** {@code <=} */
  LTE("<=", "%s <= ?"),
  /** {@code LIKE}，值为原始模式 */
  LIKE("LIKE", "%s LIKE ?"),
  /** {@code NOT LIKE}，值为原始模式 */
  NOT_LIKE("NOT LIKE", "%s NOT LIKE ?"),
  /** {@code IN}，值为集合或数组 */
  IN("IN", "%s IN (%s)"),
  /** {@code NOT IN}，值为集合或数组 */
  NOT_IN("NOT IN", "%s NOT IN (%s)"),
  /** {@code IS NULL}，忽略值 */
  IS_NULL("IS NULL", "%s IS NULL"),
  /** {@code IS NOT NULL}，忽略值 */
  IS_NOT_NULL("IS NOT NULL", "%s IS NOT NULL"),
  /** {@code BETWEEN}，值为 {@link Range} 或 2 个元素 */
  BETWEEN("BETWEEN", "%s BETWEEN ? AND ?"),
  /** {@code NOT BETWEEN}，值为 {@link Range} 或 2 个元素 */
  NOT_BETWEEN("NOT BETWEEN", "%s NOT BETWEEN ? AND ?"),
  /** 正则匹配（语法由方言决定） */
  REGEXP("REGEXP", "%s REGEXP ?"),
  /** 正则不匹配（语法由方言决定） */
  NOT_REGEXP("NOT REGEXP", "%s NOT REGEXP ?");

  private final String op;
  private final String expr;
  private final int formatArgs;

  Oper(final String op, final String expr) {
    this.op = op;
    this.expr = expr;
    this.formatArgs = expr.split("%s", -1).length - 1;
  }

  /**
   * @return 操作符文本，如 {@code >=}
   */
  public String getOp() {
    return op;
  }

  /**
   * 生成表达式，如 {@code EQ.makeExpr("a")} → {@code a = ?}。
   *
   * @param args 列名（IN 额外需要占位符列表）
   * @return 表达式
   */
  public String makeExpr(final String... args) {
    if (args.length != formatArgs) {
      throw new IllegalArgumentException(op + " needs " + formatArgs + " argument(s), got " + args.length);
    }
    return String.format(expr, (Object[]) args);
  }

  /**
   * @return 表达式是否需要绑定值
   */
  public boolean hasValue() {
    return expr.indexOf('?') >= 0;
  }

  /**
   * @return 是否为单值比较操作符（= &lt;&gt; &gt; &lt; &gt;= &lt;= LIKE NOT LIKE）
   */
  public boolean isComparison() {
    return switch (this) {
      case EQ, NE, GT, LT, GTE, LTE, LIKE, NOT_LIKE -> true;
      default -> false;
    };
  }

  @Override
  public String toString() {
    return op;
  }
}
