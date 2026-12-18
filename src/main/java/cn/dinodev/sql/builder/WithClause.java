// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.MaterializationHint;
import cn.dinodev.sql.SqlBuilder;

/**
 * WITH（公共表表达式）子句，CTE 在生成时才求值。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface WithClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return WITH 状态
   */
  WithState withState();

  /**
   * {@code WITH name AS (query)}
   *
   * @param name CTE 名称
   * @param query 查询
   * @return 构建器本身
   */
  default T with(final String name, final SqlBuilder query) {
    return with(name, query, MaterializationHint.NONE);
  }

  /**
   * {@code WITH name AS [NOT] MATERIALIZED (query)}（PostgreSQL 12+）。
   *
   * @param name CTE 名称
   * @param query 查询
   * @param hint 物化提示
   * @return 构建器本身
   */
  default T with(final String name, final SqlBuilder query, final MaterializationHint hint) {
    if (!dialect().supportsCte()) {
      throw new UnsupportedOperationException(dialect().getDialectName() + " " + dialect().getMajorVersion()
          + " does not support WITH (common table expressions)");
    }
    final MaterializationHint h = hint == null ? MaterializationHint.NONE : hint;
    if (h != MaterializationHint.NONE && !dialect().supportsMaterializedCTE()) {
      throw new UnsupportedOperationException(
          dialect().getDialectName() + " does not support MATERIALIZED / NOT MATERIALIZED hints");
    }
    final String keyword = switch (h) {
      case MATERIALIZED -> " AS MATERIALIZED (\n";
      case NOT_MATERIALIZED -> " AS NOT MATERIALIZED (\n";
      default -> " AS (\n";
    };
    withState().ctes.add(SqlPart.wrap(Conditions.alias(dialect(), name) + keyword, query, "\n)"));
    return self();
  }

  /**
   * {@code WITH RECURSIVE name AS (query)}；任一 CTE 为递归时，整个 WITH 使用 RECURSIVE。
   *
   * @param name CTE 名称
   * @param query 查询
   * @return 构建器本身
   */
  default T withRecursive(final String name, final SqlBuilder query) {
    withState().recursive = true;
    return with(name, query);
  }
}
