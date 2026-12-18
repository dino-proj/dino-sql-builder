// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.SqlBuilder;

/**
 * SELECT 列。列名与别名按标识符校验（另允许 {@code *} 与 {@code t.*}）；函数、运算等任意表达式只能通过
 * {@code columnRaw} / {@code columnOverRaw} 传入，原样拼接，只能传入可信字符串。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface SelectClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return SELECT 状态
   */
  SelectState selectState();

  /**
   * 选择多列，如 {@code columns("t.id", "t.name")}。未指定任何列时为 {@code *}。
   *
   * @param columns 列名、{@code *} 或 {@code t.*}
   * @return 构建器本身
   */
  default T columns(final String... columns) {
    for (String column : columns) {
      selectState().columns.add(SqlPart.of(Conditions.selectColumn(dialect(), column)));
    }
    return self();
  }

  /**
   * 选择单列。
   *
   * @param column 列名、{@code *} 或 {@code t.*}
   * @return 构建器本身
   */
  default T column(final String column) {
    return columns(column);
  }

  /**
   * 选择列并指定别名：{@code column AS alias}。
   *
   * @param column 列名
   * @param alias 别名
   * @return 构建器本身
   */
  default T column(final String column, final String alias) {
    selectState().columns.add(SqlPart.of(Conditions.column(dialect(), column) + " AS "
        + Conditions.alias(dialect(), alias)));
    return self();
  }

  /**
   * 选择原始表达式，如 {@code columnRaw("COUNT(*)")}；原样拼接，只能传入可信字符串。
   *
   * @param expression 表达式
   * @param params 参数
   * @return 构建器本身
   */
  default T columnRaw(final String expression, final Object... params) {
    selectState().columns.add(SqlPart.of(Conditions.requireText(expression, "column expression"), params));
    selectState().hasExpressionColumns = true;
    return self();
  }

  /**
   * 选择原始表达式并指定别名：{@code expression AS alias}。
   *
   * @param expression 表达式（可信字符串）
   * @param alias 别名
   * @return 构建器本身
   */
  default T columnRawAs(final String expression, final String alias) {
    return columnRaw(Conditions.requireText(expression, "column expression") + " AS "
        + Conditions.alias(dialect(), alias));
  }

  /**
   * 标量子查询列：{@code (subquery) AS alias}。
   *
   * @param expression 子查询
   * @param alias 别名，可为 null
   * @return 构建器本身
   */
  default T column(final SqlBuilder expression, final String alias) {
    final String suffix = alias == null ? ")" : ") AS " + Conditions.alias(dialect(), alias);
    selectState().columns.add(SqlPart.wrap("(", expression, suffix));
    selectState().hasExpressionColumns = true;
    return self();
  }

  /**
   * 窗口函数列：{@code function OVER (...) AS alias}；function 原样拼接，只能传入可信字符串。
   *
   * @param function 窗口函数表达式，如 {@code ROW_NUMBER()}
   * @param window 窗口定义
   * @param alias 别名
   * @return 构建器本身
   */
  default T columnOverRaw(final String function, final WindowSpec window, final String alias) {
    return columnRawAs(Conditions.requireText(function, "function") + " " + window.toSql(), alias);
  }

  /**
   * SELECT DISTINCT。
   *
   * @return 构建器本身
   */
  default T distinct() {
    selectState().distinct = true;
    return self();
  }
}
