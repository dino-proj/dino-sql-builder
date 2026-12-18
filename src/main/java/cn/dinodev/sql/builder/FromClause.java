// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.SqlBuilder;

/**
 * FROM 子句。表名与别名按标识符校验。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface FromClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return FROM 列表
   */
  PartList fromState();

  /**
   * 添加数据源表。
   *
   * @param table 表名（可带 schema）
   * @return 构建器本身
   */
  default T from(final String table) {
    fromState().add(SqlPart.of(Conditions.table(dialect(), table, null)));
    return self();
  }

  /**
   * 添加数据源表并指定别名。
   *
   * @param table 表名
   * @param alias 别名
   * @return 构建器本身
   */
  default T from(final String table, final String alias) {
    fromState().add(SqlPart.of(Conditions.table(dialect(), table, alias)));
    return self();
  }

  /**
   * 添加子查询数据源。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @return 构建器本身
   */
  default T from(final SqlBuilder subQuery, final String alias) {
    fromState().add(SqlPart.wrap("(", subQuery, ") AS " + Conditions.alias(dialect(), alias)));
    return self();
  }
}
