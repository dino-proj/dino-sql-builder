// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.Objects;
import java.util.function.Consumer;

import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;

/**
 * UPDATE 语句构建器。
 * <ul>
 *   <li>多表更新：MySQL 使用 {@code innerJoin(...)}，PostgreSQL 使用 {@code from(...)}；</li>
 *   <li>{@code RETURNING}（PostgreSQL）、{@code LIMIT}（MySQL）。</li>
 * </ul>
 * <b>安全护栏</b>：没有 WHERE 条件（{@code scope} 不计入）时 {@link #build()} 抛出 {@link IllegalStateException}，
 * 确需全表更新请调用 {@link #allowFullTable()}。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public final class UpdateSqlBuilder implements SqlBuilder, WithClause<UpdateSqlBuilder>,
    SetClause<UpdateSqlBuilder>, JoinClause<UpdateSqlBuilder>, FromClause<UpdateSqlBuilder>,
    WhereClause<UpdateSqlBuilder> {

  private final Dialect dialect;
  private final String table;
  private final WithState with = new WithState();
  private final SetState sets = new SetState();
  private final PartList joins = new PartList();
  private final PartList from = new PartList();
  private final ConditionList where = new ConditionList();
  private final Returning returning = new Returning();
  private boolean allowFullTable;
  private int limit;

  private UpdateSqlBuilder(final Dialect dialect, final String table) {
    this.dialect = Objects.requireNonNull(dialect, "dialect");
    this.table = table;
  }

  /**
   * {@code UPDATE table}
   *
   * @param dialect 方言
   * @param table 表名
   * @return 构建器
   */
  public static UpdateSqlBuilder create(final Dialect dialect, final String table) {
    return new UpdateSqlBuilder(dialect, Conditions.table(dialect, table, null));
  }

  /**
   * {@code UPDATE table AS alias}
   *
   * @param dialect 方言
   * @param table 表名
   * @param alias 别名
   * @return 构建器
   */
  public static UpdateSqlBuilder create(final Dialect dialect, final String table, final String alias) {
    return new UpdateSqlBuilder(dialect, Conditions.table(dialect, table, alias));
  }

  // ==================== UPDATE 专用赋值 ====================

  /**
   * {@code column = column + 1}
   *
   * @param column 列名
   * @return 构建器本身
   */
  public UpdateSqlBuilder increment(final String column) {
    return increment(column, 1);
  }

  /**
   * {@code column = column + ?}
   *
   * @param column 列名
   * @param delta 增量
   * @return 构建器本身
   */
  public UpdateSqlBuilder increment(final String column, final Number delta) {
    return arithmetic(column, "+", delta);
  }

  /**
   * {@code column = column - 1}
   *
   * @param column 列名
   * @return 构建器本身
   */
  public UpdateSqlBuilder decrement(final String column) {
    return decrement(column, 1);
  }

  /**
   * {@code column = column - ?}
   *
   * @param column 列名
   * @param delta 减量
   * @return 构建器本身
   */
  public UpdateSqlBuilder decrement(final String column, final Number delta) {
    return arithmetic(column, "-", delta);
  }

  /**
   * {@code column = column * ?}
   *
   * @param column 列名
   * @param factor 乘数
   * @return 构建器本身
   */
  public UpdateSqlBuilder multiply(final String column, final Number factor) {
    return arithmetic(column, "*", factor);
  }

  /**
   * {@code column = column / ?}
   *
   * @param column 列名
   * @param divisor 除数
   * @return 构建器本身
   */
  public UpdateSqlBuilder divide(final String column, final Number divisor) {
    return arithmetic(column, "/", divisor);
  }

  private UpdateSqlBuilder arithmetic(final String column, final String op, final Number value) {
    Objects.requireNonNull(value, "value");
    final String col = Conditions.column(dialect, column);
    return setRaw(col, col + " " + op + " ?", value);
  }

  /**
   * 在文本列末尾追加（MySQL {@code CONCAT(col, ?)}，PostgreSQL {@code col || ?}）。
   *
   * @param column 列名
   * @param value 追加的文本
   * @return 构建器本身
   */
  public UpdateSqlBuilder appendText(final String column, final CharSequence value) {
    return setRaw(column, dialect.makeStringConcat(Conditions.column(dialect, column)), value);
  }

  /**
   * 在文本列开头插入。
   *
   * @param column 列名
   * @param value 插入的文本
   * @return 构建器本身
   */
  public UpdateSqlBuilder prependText(final String column, final CharSequence value) {
    return setRaw(column, dialect.makeStringPrepend(Conditions.column(dialect, column)), value);
  }

  /**
   * 对 JSON 列执行链式操作。
   *
   * @param column 列名
   * @param operations 操作
   * @return 构建器本身
   */
  public UpdateSqlBuilder json(final String column, final Consumer<JsonOperations> operations) {
    return applyJson(column, JsonType.JSON, operations);
  }

  /**
   * 对 JSONB 列执行链式操作。
   *
   * @param column 列名
   * @param operations 操作
   * @return 构建器本身
   */
  public UpdateSqlBuilder jsonb(final String column, final Consumer<JsonOperations> operations) {
    return applyJson(column, JsonType.JSONB, operations);
  }

  private UpdateSqlBuilder applyJson(final String column, final JsonType type,
      final Consumer<JsonOperations> operations) {
    final String col = Conditions.column(dialect, column);
    final JsonOperations ops = new JsonOperations(dialect.jsonDialect(), type, col);
    operations.accept(ops);
    final SqlPart part = ops.apply();
    if (part != null) {
      sets.add(col, part);
    }
    return this;
  }

  // ==================== 其他 ====================

  /**
   * 显式允许没有 WHERE 条件的全表更新。
   *
   * @return 构建器本身
   */
  public UpdateSqlBuilder allowFullTable() {
    this.allowFullTable = true;
    return this;
  }

  /**
   * 限制更新行数（MySQL）。
   *
   * @param limit 行数，必须大于 0
   * @return 构建器本身
   * @throws UnsupportedOperationException 方言不支持时抛出
   */
  public UpdateSqlBuilder limit(final int limit) {
    if (!dialect.supportsUpdateDeleteLimit()) {
      throw new UnsupportedOperationException(dialect.getDialectName() + " does not support UPDATE ... LIMIT");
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
  public UpdateSqlBuilder returning(final String... columns) {
    returning.add(dialect, columns);
    return this;
  }

  /**
   * 生成 UPDATE SQL。
   *
   * @return SQL 与参数
   * @throws IllegalStateException 没有 SET，或没有 WHERE 且未调用 {@link #allowFullTable()}
   * @throws UnsupportedOperationException 使用了方言不支持的 JOIN / FROM
   */
  @Override
  public SqlFragment build() {
    if (sets.isEmpty()) {
      throw new IllegalStateException("UPDATE requires at least one SET expression");
    }
    if (!where.hasConditions() && !allowFullTable) {
      throw new IllegalStateException(
          "UPDATE without WHERE is not allowed; call allowFullTable() to update all rows explicitly");
    }
    if (!joins.isEmpty() && !dialect.supportsUpdateJoin()) {
      throw new UnsupportedOperationException(
          dialect.getDialectName() + " does not support JOIN in UPDATE, use from(...) instead");
    }
    if (!from.isEmpty() && !dialect.supportsUpdateFrom()) {
      throw new UnsupportedOperationException(
          dialect.getDialectName() + " does not support UPDATE ... FROM, use innerJoin(...) instead");
    }
    final SqlBuffer out = new SqlBuffer();
    with.render(out);
    out.append("UPDATE ").append(table);
    joins.render(out, "", "");
    sets.renderUpdate(out);
    from.render(out, " FROM ", ", ");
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
  public UpdateSqlBuilder self() {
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
  public SetState setState() {
    return sets;
  }

  @Override
  public PartList joinState() {
    return joins;
  }

  @Override
  public PartList fromState() {
    return from;
  }

  @Override
  public ConditionList whereState() {
    return where;
  }
}
