// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

/**
 * GROUP BY 子句。{@code groupBy} 的列名按标识符校验；任意表达式使用 {@code groupByRaw}（原样拼接，只能传入可信字符串）。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface GroupByClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return GROUP BY 列表
   */
  PartList groupByState();

  /**
   * 按列分组，列名按标识符校验。
   *
   * @param columns 列名
   * @return 构建器本身
   */
  default T groupBy(final String... columns) {
    for (String column : columns) {
      groupByState().add(SqlPart.of(Conditions.column(dialect(), column)));
    }
    return self();
  }

  /**
   * 按原始表达式分组，如 {@code groupByRaw("DATE(create_at)")}；原样拼接，只能传入可信字符串。
   *
   * @param expressions 表达式
   * @return 构建器本身
   */
  default T groupByRaw(final String... expressions) {
    for (String expression : expressions) {
      groupByState().add(SqlPart.of(Conditions.requireText(expression, "group by expression")));
    }
    return self();
  }

  /**
   * {@code GROUP BY ALL}（PostgreSQL 19+）。
   *
   * @return 构建器本身
   * @throws UnsupportedOperationException 方言不支持时抛出
   */
  default T groupByAll() {
    if (!dialect().supportsGroupByAll()) {
      throw new UnsupportedOperationException(
          "GROUP BY ALL is not supported by " + dialect().getDialectName() + " " + dialect().getMajorVersion());
    }
    return groupByRaw("ALL");
  }
}
