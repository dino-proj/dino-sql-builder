// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.SqlBuilder;

/**
 * UNION 子句。成员查询带 ORDER BY / LIMIT / 行锁时自动加括号；本查询的 ORDER BY / LIMIT 作用于整个 UNION 结果。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-02
 */
public interface UnionClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return UNION 列表
   */
  PartList unionState();

  private T addUnion(final String keyword, final SqlBuilder query) {
    java.util.Objects.requireNonNull(query, "union query cannot be null");
    unionState().add(out -> {
      out.append(keyword);
      if (query instanceof SelectSqlBuilder select && select.hasTail()) {
        out.append('(').embed(query).append(')');
      } else {
        out.embed(query);
      }
    });
    return self();
  }

  /**
   * {@code UNION}（去重），生成时才求值。
   *
   * @param query 查询
   * @return 构建器本身
   */
  default T union(final SqlBuilder query) {
    return addUnion("\nUNION\n", query);
  }

  /**
   * {@code UNION ALL}，生成时才求值。
   *
   * @param query 查询
   * @return 构建器本身
   */
  default T unionAll(final SqlBuilder query) {
    return addUnion("\nUNION ALL\n", query);
  }
}
