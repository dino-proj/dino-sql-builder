// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.function.Consumer;

import cn.dinodev.sql.Oper;

/**
 * HAVING 子句。语法与 WHERE 相同：链式条件以 AND 连接，OR 只能写在分组里
 * （{@link #havingAnyOf(Consumer)} / {@link #havingAllOf(Consumer)}）。列名按标识符校验；任意表达式只能通过
 * {@link #havingRaw(String, Object...)} 传入。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-31
 */
public interface HavingClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return HAVING 条件列表
   */
  ConditionList havingState();

  private T addHaving(final String expr, final Oper op, final Object value) {
    Conditions.add(havingState(), Conditions.compare(dialect(), expr, op, value));
    return self();
  }

  /**
   * 原始表达式，如 {@code havingRaw("SUM(amount) > ?", 100)}；原样拼接，只能传入可信字符串。
   *
   * @param expr 表达式
   * @param params 参数
   * @return 构建器本身
   */
  default T havingRaw(final String expr, final Object... params) {
    Conditions.raw(havingState(), expr, params);
    return self();
  }

  /**
   * 分组列条件 {@code column op value}。
   *
   * @param column 分组列
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T having(final String column, final Oper op, final Object value) {
    return addHaving(Conditions.column(dialect(), column), op, value);
  }

  /**
   * {@code COUNT(*) op value}。
   *
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingCount(final Oper op, final long value) {
    return addHaving("COUNT(*)", op, value);
  }

  /**
   * {@code COUNT(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingCount(final String column, final Oper op, final long value) {
    return addHaving(Conditions.aggregate(dialect(), "COUNT", column), op, value);
  }

  /**
   * {@code SUM(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingSum(final String column, final Oper op, final Object value) {
    return addHaving(Conditions.aggregate(dialect(), "SUM", column), op, value);
  }

  /**
   * {@code AVG(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingAvg(final String column, final Oper op, final Object value) {
    return addHaving(Conditions.aggregate(dialect(), "AVG", column), op, value);
  }

  /**
   * {@code MAX(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingMax(final String column, final Oper op, final Object value) {
    return addHaving(Conditions.aggregate(dialect(), "MAX", column), op, value);
  }

  /**
   * {@code MIN(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 构建器本身
   */
  default T havingMin(final String column, final Oper op, final Object value) {
    return addHaving(Conditions.aggregate(dialect(), "MIN", column), op, value);
  }

  /**
   * 任一条件成立：追加 {@code AND (c1 OR c2 ...)}。
   * <pre>{@code
   * .havingAnyOf(h -> h.sum("amount", Oper.GTE, 1000).count(Oper.GT, 20))
   * // HAVING (SUM(amount) >= ? OR COUNT(*) > ?)
   * }</pre>
   *
   * @param group 分组内容（组内条件以 OR 连接）
   * @return 构建器本身
   */
  default T havingAnyOf(final Consumer<HavingGroup> group) {
    Conditions.group(havingState(), HavingGroup.build(dialect(), Logic.OR, group));
    return self();
  }

  /**
   * 全部条件成立：追加 {@code AND (c1 AND c2 ...)}。
   *
   * @param group 分组内容（组内条件以 AND 连接）
   * @return 构建器本身
   */
  default T havingAllOf(final Consumer<HavingGroup> group) {
    Conditions.group(havingState(), HavingGroup.build(dialect(), Logic.AND, group));
    return self();
  }
}
