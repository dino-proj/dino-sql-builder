// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.Objects;

import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;

/**
 * DELETE 语句构建器，支持 WITH、WHERE、RETURNING（PostgreSQL）与 LIMIT（MySQL）。
 * <p>
 * <b>安全护栏</b>：没有 WHERE 条件（{@code scope} 不计入）时 {@link #build()} 抛出 {@link IllegalStateException}，
 * 确需全表删除请调用 {@link #allowFullTable()}。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public final class DeleteSqlBuilder implements SqlBuilder, WithClause<DeleteSqlBuilder>,
    WhereClause<DeleteSqlBuilder> {

  private final Dialect dialect;
  private final String table;
  private final WithState with = new WithState();
  private final ConditionList where = new ConditionList();
  private final Returning returning = new Returning();
  private boolean allowFullTable;
  private int limit;

  private DeleteSqlBuilder(final Dialect dialect, final String table) {
    this.dialect = Objects.requireNonNull(dialect, "dialect");
    this.table = table;
  }

  /**
   * {@code DELETE FROM table}
   *
   * @param dialect 方言
   * @param table 表名
   * @return 构建器
   */
  public static DeleteSqlBuilder create(final Dialect dialect, final String table) {
    return new DeleteSqlBuilder(dialect, Conditions.table(dialect, table, null));
  }

  /**
   * {@code DELETE FROM table AS alias}
   *
   * @param dialect 方言
   * @param table 表名
   * @param alias 别名
   * @return 构建器
   */
  public static DeleteSqlBuilder create(final Dialect dialect, final String table, final String alias) {
    return new DeleteSqlBuilder(dialect, Conditions.table(dialect, table, alias));
  }

  /**
   * 显式允许没有 WHERE 条件的全表删除。
   *
   * @return 构建器本身
   */
  public DeleteSqlBuilder allowFullTable() {
    this.allowFullTable = true;
    return this;
  }

  /**
   * 限制删除行数（MySQL）。
   *
   * @param limit 行数，必须大于 0
   * @return 构建器本身
   * @throws UnsupportedOperationException 方言不支持时抛出
   */
  public DeleteSqlBuilder limit(final int limit) {
    if (!dialect.supportsUpdateDeleteLimit()) {
      throw new UnsupportedOperationException(dialect.getDialectName() + " does not support DELETE ... LIMIT");
    }
    this.limit = Builders.requireLimit(limit);
    return this;
  }

  /**
   * {@code RETURNING columns}（PostgreSQL）。
   *
   * @param columns 返回列
   * @return 构建器本身
   */
  public DeleteSqlBuilder returning(final String... columns) {
    returning.add(dialect, columns);
    return this;
  }

  /**
   * 生成 DELETE SQL。
   *
   * @return SQL 与参数
   * @throws IllegalStateException 没有 WHERE 且未调用 {@link #allowFullTable()}
   */
  @Override
  public SqlFragment build() {
    if (!where.hasConditions() && !allowFullTable) {
      throw new IllegalStateException(
          "DELETE without WHERE is not allowed; call allowFullTable() to delete all rows explicitly");
    }
    final SqlBuffer out = new SqlBuffer();
    with.render(out);
    out.append("DELETE FROM ").append(table);
    where.render(out, " WHERE ");
    if (limit > 0) {
      out.append(" LIMIT ").append(String.valueOf(limit));
    }
    returning.render(out);
    return out.toFragment(dialect);
  }

  @Override
  public String toString() {
    return Builders.describe(this);
  }

  @Override
  public DeleteSqlBuilder self() {
    return this;
  }

  @Override
  public Dialect dialect() {
    return dialect;
  }

  @Override
  public WithState withState() {
    return with;
  }

  @Override
  public ConditionList whereState() {
    return where;
  }
}
