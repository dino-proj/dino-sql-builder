// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.SqlBuilder;

/**
 * ORDER BY 子句。
 * <p>
 * <b>安全约定</b>：接收“列名”的方法（{@code orderBy}、{@code orderByAsc}、{@code orderByDesc} 等）只接受简单标识符
 * （如 {@code t.create_at}，或使用方言引号的整段标识符：MySQL {@code `order`}、PostgreSQL {@code "order"}），
 * 可以直接使用外部输入的排序字段；只有 {@code orderByRaw} 原样拼接表达式。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-01
 */
public interface OrderByClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return ORDER BY 列表
   */
  PartList orderByState();

  /**
   * 按列排序。
   *
   * @param column 列名（简单标识符）
   * @param ascending true 升序，false 降序
   * @return 构建器本身
   * @throws IllegalArgumentException 列名不是简单标识符时抛出
   */
  default T orderBy(final String column, final boolean ascending) {
    orderByState().add(SqlPart.of(Conditions.column(dialect(), column) + (ascending ? " ASC" : " DESC")));
    return self();
  }

  /**
   * 按列排序并指定 NULL 位置。MySQL 不支持 {@code NULLS FIRST/LAST}，会以 {@code col IS NULL} 排序模拟。
   *
   * @param column 列名（简单标识符）
   * @param ascending true 升序，false 降序
   * @param nulls NULL 位置
   * @return 构建器本身
   */
  default T orderBy(final String column, final boolean ascending, final NullsOrder nulls) {
    orderByState().add(SqlPart.of(dialect().makeOrderBy(Conditions.column(dialect(), column), ascending,
        nulls == null ? NullsOrder.NONE : nulls)));
    return self();
  }

  /**
   * 按多列升序。
   *
   * @param columns 列名（简单标识符）
   * @return 构建器本身
   */
  default T orderByAsc(final String... columns) {
    for (String column : columns) {
      orderBy(column, true);
    }
    return self();
  }

  /**
   * 按多列降序。
   *
   * @param columns 列名（简单标识符）
   * @return 构建器本身
   */
  default T orderByDesc(final String... columns) {
    for (String column : columns) {
      orderBy(column, false);
    }
    return self();
  }

  /**
   * 按 SELECT 列位置排序，如 {@code ORDER BY 2 DESC}。
   *
   * @param position 列位置，从 1 开始
   * @param ascending true 升序，false 降序
   * @return 构建器本身
   */
  default T orderByPosition(final int position, final boolean ascending) {
    if (position < 1) {
      throw new IllegalArgumentException("Position must be >= 1, got: " + position);
    }
    orderByState().add(SqlPart.of(position + (ascending ? " ASC" : " DESC")));
    return self();
  }

  /**
   * 按列与排序规则排序：{@code column COLLATE collation ASC}。
   *
   * @param column 列名（简单标识符）
   * @param ascending true 升序，false 降序
   * @param collation 排序规则名（简单标识符）
   * @return 构建器本身
   */
  default T orderByCollate(final String column, final boolean ascending, final String collation) {
    orderByState().add(SqlPart.of(Conditions.column(dialect(), column) + " COLLATE "
        + Conditions.ident(dialect(), collation, "collation") + (ascending ? " ASC" : " DESC")));
    return self();
  }

  /**
   * 按原始表达式排序（原样拼接，只能传入可信字符串），如 {@code orderByRaw("COUNT(*) DESC")}。
   *
   * @param expressions 排序表达式
   * @return 构建器本身
   */
  default T orderByRaw(final String... expressions) {
    for (String expression : expressions) {
      orderByState().add(SqlPart.of(Conditions.requireText(expression, "order by expression")));
    }
    return self();
  }

  /**
   * 按带参数的表达式（如 {@code CaseWhen}）排序：{@code (expr) ASC}，生成时才求值。
   *
   * @param expression 表达式构建器
   * @param ascending true 升序，false 降序
   * @return 构建器本身
   */
  default T orderBy(final SqlBuilder expression, final boolean ascending) {
    orderByState().add(SqlPart.wrap("(", expression, ascending ? ") ASC" : ") DESC"));
    return self();
  }
}
