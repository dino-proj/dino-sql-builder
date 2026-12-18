// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.function.Consumer;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.dialect.Dialect;

/**
 * HAVING 中括号内的条件组，见 {@link HavingClause#havingAnyOf} / {@link HavingClause#havingAllOf}。
 * 组内所有条件使用同一个连接符（anyOf 为 OR，allOf 为 AND），可继续嵌套。
 *
 * @author Cody Lu
 * @since 2026-12-18
 */
public final class HavingGroup implements ClauseSupport<HavingGroup> {

  private final Dialect dialect;
  private final ConditionList conditions;

  private HavingGroup(final Dialect dialect, final Logic joiner) {
    this.dialect = dialect;
    this.conditions = new ConditionList(joiner, true);
  }

  static ConditionList build(final Dialect dialect, final Logic joiner, final Consumer<HavingGroup> body) {
    final HavingGroup group = new HavingGroup(dialect, joiner);
    body.accept(group);
    return group.conditions;
  }

  private HavingGroup add(final String expr, final Oper op, final Object value) {
    Conditions.add(conditions, Conditions.compare(dialect, expr, op, value));
    return this;
  }

  /**
   * 分组列条件 {@code column op value}。
   *
   * @param column 分组列
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup column(final String column, final Oper op, final Object value) {
    return add(Conditions.column(dialect, column), op, value);
  }

  /**
   * {@code COUNT(*) op value}。
   *
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup count(final Oper op, final long value) {
    return add("COUNT(*)", op, value);
  }

  /**
   * {@code COUNT(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup count(final String column, final Oper op, final long value) {
    return add(Conditions.aggregate(dialect, "COUNT", column), op, value);
  }

  /**
   * {@code SUM(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup sum(final String column, final Oper op, final Object value) {
    return add(Conditions.aggregate(dialect, "SUM", column), op, value);
  }

  /**
   * {@code AVG(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup avg(final String column, final Oper op, final Object value) {
    return add(Conditions.aggregate(dialect, "AVG", column), op, value);
  }

  /**
   * {@code MAX(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup max(final String column, final Oper op, final Object value) {
    return add(Conditions.aggregate(dialect, "MAX", column), op, value);
  }

  /**
   * {@code MIN(column) op value}。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前分组
   */
  public HavingGroup min(final String column, final Oper op, final Object value) {
    return add(Conditions.aggregate(dialect, "MIN", column), op, value);
  }

  /**
   * 原始表达式；原样拼接，只能传入可信字符串。
   *
   * @param expr 表达式
   * @param params 参数
   * @return 当前分组
   */
  public HavingGroup raw(final String expr, final Object... params) {
    Conditions.raw(conditions, expr, params);
    return this;
  }

  /**
   * 嵌套的 OR 分组。
   *
   * @param group 分组内容
   * @return 当前分组
   */
  public HavingGroup anyOf(final Consumer<HavingGroup> group) {
    Conditions.group(conditions, build(dialect, Logic.OR, group));
    return this;
  }

  /**
   * 嵌套的 AND 分组。
   *
   * @param group 分组内容
   * @return 当前分组
   */
  public HavingGroup allOf(final Consumer<HavingGroup> group) {
    Conditions.group(conditions, build(dialect, Logic.AND, group));
    return this;
  }

  @Override
  public HavingGroup self() {
    return this;
  }

  @Override
  public Dialect dialect() {
    return dialect;
  }
}
