// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.SqlBuilder;

/**
 * JOIN 子句。
 * <p>
 * 类型化方法 {@code xxxJoin(table, alias, leftColumn, rightColumn)} 生成 {@code ON left = right}，表名、别名、列名均按标识符校验；
 * 复杂的 ON 条件使用 {@code xxxJoinRaw(table, alias, on, params)}，ON 表达式原样拼接，只能传入可信字符串，值请用 {@code ?} 绑定。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface JoinClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return JOIN 列表
   */
  PartList joinState();

  private T addJoin(final String type, final String source, final String on, final Object... params) {
    final StringBuilder sb = new StringBuilder(" ").append(type).append(' ').append(source);
    if (on != null) {
      sb.append(" ON ").append(on);
    }
    joinState().add(SqlPart.of(sb.toString(), params));
    return self();
  }

  private String onEq(final String leftColumn, final String rightColumn) {
    return Conditions.column(dialect(), leftColumn) + " = " + Conditions.column(dialect(), rightColumn);
  }

  private T addSubQueryJoin(final String type, final SqlBuilder subQuery, final String alias, final String on,
      final Object... params) {
    final SqlPart wrapped = SqlPart.wrap(" " + type + " (", subQuery, ") AS " + Conditions.alias(dialect(), alias));
    final SqlPart onPart = SqlPart.of(" ON " + on, params);
    joinState().add(out -> {
      wrapped.render(out);
      onPart.render(out);
    });
    return self();
  }

  private void requireFullJoin() {
    if (!dialect().supportsFullJoin()) {
      throw new UnsupportedOperationException(dialect().getDialectName() + " does not support FULL JOIN");
    }
  }

  /**
   * JOIN table [AS alias] ON leftColumn = rightColumn。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T innerJoin(final String table, final String alias, final String leftColumn, final String rightColumn) {
    return addJoin("JOIN", Conditions.table(dialect(), table, alias), onEq(leftColumn, rightColumn));
  }

  /**
   * JOIN table [AS alias] ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T innerJoinRaw(final String table, final String alias, final String on, final Object... params) {
    return addJoin("JOIN", Conditions.table(dialect(), table, alias), Conditions.requireText(on, "on condition"),
        params);
  }

  /**
   * JOIN (子查询) AS alias ON leftColumn = rightColumn。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T innerJoin(final SqlBuilder subQuery, final String alias, final String leftColumn,
      final String rightColumn) {
    return addSubQueryJoin("JOIN", subQuery, alias, onEq(leftColumn, rightColumn));
  }

  /**
   * JOIN (子查询) AS alias ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T innerJoinRaw(final SqlBuilder subQuery, final String alias, final String on, final Object... params) {
    return addSubQueryJoin("JOIN", subQuery, alias, Conditions.requireText(on, "on condition"), params);
  }

  /**
   * LEFT JOIN table [AS alias] ON leftColumn = rightColumn。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T leftJoin(final String table, final String alias, final String leftColumn, final String rightColumn) {
    return addJoin("LEFT JOIN", Conditions.table(dialect(), table, alias), onEq(leftColumn, rightColumn));
  }

  /**
   * LEFT JOIN table [AS alias] ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T leftJoinRaw(final String table, final String alias, final String on, final Object... params) {
    return addJoin("LEFT JOIN", Conditions.table(dialect(), table, alias), Conditions.requireText(on, "on condition"),
        params);
  }

  /**
   * LEFT JOIN (子查询) AS alias ON leftColumn = rightColumn。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T leftJoin(final SqlBuilder subQuery, final String alias, final String leftColumn,
      final String rightColumn) {
    return addSubQueryJoin("LEFT JOIN", subQuery, alias, onEq(leftColumn, rightColumn));
  }

  /**
   * LEFT JOIN (子查询) AS alias ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T leftJoinRaw(final SqlBuilder subQuery, final String alias, final String on, final Object... params) {
    return addSubQueryJoin("LEFT JOIN", subQuery, alias, Conditions.requireText(on, "on condition"), params);
  }

  /**
   * RIGHT JOIN table [AS alias] ON leftColumn = rightColumn。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T rightJoin(final String table, final String alias, final String leftColumn, final String rightColumn) {
    return addJoin("RIGHT JOIN", Conditions.table(dialect(), table, alias), onEq(leftColumn, rightColumn));
  }

  /**
   * RIGHT JOIN table [AS alias] ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T rightJoinRaw(final String table, final String alias, final String on, final Object... params) {
    return addJoin("RIGHT JOIN", Conditions.table(dialect(), table, alias), Conditions.requireText(on, "on condition"),
        params);
  }

  /**
   * RIGHT JOIN (子查询) AS alias ON leftColumn = rightColumn。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T rightJoin(final SqlBuilder subQuery, final String alias, final String leftColumn,
      final String rightColumn) {
    return addSubQueryJoin("RIGHT JOIN", subQuery, alias, onEq(leftColumn, rightColumn));
  }

  /**
   * RIGHT JOIN (子查询) AS alias ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T rightJoinRaw(final SqlBuilder subQuery, final String alias, final String on, final Object... params) {
    return addSubQueryJoin("RIGHT JOIN", subQuery, alias, Conditions.requireText(on, "on condition"), params);
  }

  /**
   * FULL JOIN table [AS alias] ON leftColumn = rightColumn。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T fullJoin(final String table, final String alias, final String leftColumn, final String rightColumn) {
    requireFullJoin();
    return addJoin("FULL JOIN", Conditions.table(dialect(), table, alias), onEq(leftColumn, rightColumn));
  }

  /**
   * FULL JOIN table [AS alias] ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T fullJoinRaw(final String table, final String alias, final String on, final Object... params) {
    requireFullJoin();
    return addJoin("FULL JOIN", Conditions.table(dialect(), table, alias), Conditions.requireText(on, "on condition"),
        params);
  }

  /**
   * FULL JOIN (子查询) AS alias ON leftColumn = rightColumn。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param leftColumn 左侧列
   * @param rightColumn 右侧列
   * @return 构建器本身
   */
  default T fullJoin(final SqlBuilder subQuery, final String alias, final String leftColumn,
      final String rightColumn) {
    requireFullJoin();
    return addSubQueryJoin("FULL JOIN", subQuery, alias, onEq(leftColumn, rightColumn));
  }

  /**
   * FULL JOIN (子查询) AS alias ON 原始条件；ON 原样拼接，只能传入可信字符串。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @param on ON 条件
   * @param params ON 条件参数
   * @return 构建器本身
   */
  default T fullJoinRaw(final SqlBuilder subQuery, final String alias, final String on, final Object... params) {
    requireFullJoin();
    return addSubQueryJoin("FULL JOIN", subQuery, alias, Conditions.requireText(on, "on condition"), params);
  }

  /**
   * CROSS JOIN table [AS alias]。
   *
   * @param table 表名
   * @param alias 别名，可为 null
   * @return 构建器本身
   */
  default T crossJoin(final String table, final String alias) {
    return addJoin("CROSS JOIN", Conditions.table(dialect(), table, alias), null);
  }

  /**
   * JOIN table USING (columns)。
   *
   * @param table 表名
   * @param columns 同名关联列
   * @return 构建器本身
   */
  default T innerJoinUsing(final String table, final String... columns) {
    return addJoin("JOIN", using(table, columns), null);
  }

  /**
   * LEFT JOIN table USING (columns)。
   *
   * @param table 表名
   * @param columns 同名关联列
   * @return 构建器本身
   */
  default T leftJoinUsing(final String table, final String... columns) {
    return addJoin("LEFT JOIN", using(table, columns), null);
  }

  private String using(final String table, final String... columns) {
    if (columns == null || columns.length == 0) {
      throw new IllegalArgumentException("USING columns cannot be empty");
    }
    return Conditions.table(dialect(), table, null) + " USING ("
        + String.join(", ", Conditions.columns(dialect(), java.util.Arrays.asList(columns))) + ")";
  }

  /**
   * NATURAL JOIN table。
   *
   * @param table 表名
   * @return 构建器本身
   */
  default T naturalJoin(final String table) {
    return addJoin("NATURAL JOIN", Conditions.table(dialect(), table, null), null);
  }
}
