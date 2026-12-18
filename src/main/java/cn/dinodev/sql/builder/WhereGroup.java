// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.dialect.Dialect;

/**
 * 括号内的条件组，见 {@link WhereClause#anyOf} / {@link WhereClause#allOf}。组内所有条件使用同一个连接符
 * （anyOf 为 OR，allOf 为 AND），可继续嵌套；组内不能使用作用域条件（{@code scope*}）。
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public final class WhereGroup implements WhereClause<WhereGroup> {

  private final Dialect dialect;
  private final ConditionList conditions;

  WhereGroup(final Dialect dialect, final Logic joiner) {
    this.dialect = dialect;
    this.conditions = new ConditionList(joiner, true);
  }

  @Override
  public WhereGroup self() {
    return this;
  }

  @Override
  public Dialect dialect() {
    return dialect;
  }

  @Override
  public ConditionList whereState() {
    return conditions;
  }
}
