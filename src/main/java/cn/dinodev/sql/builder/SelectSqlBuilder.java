// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.Objects;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;

/**
 * SELECT 语句构建器。
 * <pre>{@code
 * SqlFragment q = SelectSqlBuilder.create(dialect, "users")
 *     .columns("id", "name")
 *     .eq("status", 1)
 *     .orderByDesc("id")
 *     .limit(10)
 *     .build();
 * // SELECT id, name FROM users WHERE status = ? ORDER BY id DESC LIMIT 10   [1]
 * }</pre>
 * 构建器可变且非线程安全；{@link #build()} 返回的 {@link SqlFragment} 不可变。
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public final class SelectSqlBuilder implements SqlBuilder,
    WithClause<SelectSqlBuilder>,
    SelectClause<SelectSqlBuilder>,
    FromClause<SelectSqlBuilder>,
    JoinClause<SelectSqlBuilder>,
    WhereClause<SelectSqlBuilder>,
    GroupByClause<SelectSqlBuilder>,
    HavingClause<SelectSqlBuilder>,
    UnionClause<SelectSqlBuilder>,
    OrderByClause<SelectSqlBuilder>,
    LimitClause<SelectSqlBuilder> {

  private final Dialect dialect;
  private final WithState with = new WithState();
  private final SelectState select = new SelectState();
  private final PartList from = new PartList();
  private final PartList joins = new PartList();
  private final ConditionList where = new ConditionList();
  private final PartList groupBy = new PartList();
  private final ConditionList having = new ConditionList();
  private final PartList unions = new PartList();
  private final PartList orderBy = new PartList();
  private final LimitState limit = new LimitState();
  private LockMode lockMode;
  private LockWait lockWait = LockWait.WAIT;

  private SelectSqlBuilder(final Dialect dialect) {
    this.dialect = Objects.requireNonNull(dialect, "dialect");
  }

  /**
   * 创建不带 FROM 的查询（可后续调用 {@code from(...)}）。
   *
   * @param dialect 方言
   * @return 构建器
   */
  public static SelectSqlBuilder create(final Dialect dialect) {
    return new SelectSqlBuilder(dialect);
  }

  /**
   * {@code SELECT ... FROM table}
   *
   * @param dialect 方言
   * @param table 表名
   * @return 构建器
   */
  public static SelectSqlBuilder create(final Dialect dialect, final String table) {
    return new SelectSqlBuilder(dialect).from(table);
  }

  /**
   * {@code SELECT ... FROM table AS alias}
   *
   * @param dialect 方言
   * @param table 表名
   * @param alias 别名
   * @return 构建器
   */
  public static SelectSqlBuilder create(final Dialect dialect, final String table, final String alias) {
    return new SelectSqlBuilder(dialect).from(table, alias);
  }

  /**
   * {@code SELECT ... FROM (subQuery) AS alias}，方言取自子查询。
   *
   * @param subQuery 子查询
   * @param alias 别名
   * @return 构建器
   */
  public static SelectSqlBuilder create(final SelectSqlBuilder subQuery, final String alias) {
    return new SelectSqlBuilder(subQuery.dialect).from(subQuery, alias);
  }

  // ==================== 行锁 ====================

  /**
   * 设置行锁，位于 LIMIT 之后。
   *
   * @param mode 锁模式
   * @param wait 等待策略，null 表示等待
   * @return 构建器本身
   */
  public SelectSqlBuilder lock(final LockMode mode, final LockWait wait) {
    this.lockMode = Objects.requireNonNull(mode, "mode");
    this.lockWait = wait == null ? LockWait.WAIT : wait;
    return this;
  }

  /**
   * {@code FOR UPDATE}
   *
   * @return 构建器本身
   */
  public SelectSqlBuilder forUpdate() {
    return lock(LockMode.FOR_UPDATE, LockWait.WAIT);
  }

  /**
   * {@code FOR UPDATE NOWAIT}
   *
   * @return 构建器本身
   */
  public SelectSqlBuilder forUpdateNoWait() {
    return lock(LockMode.FOR_UPDATE, LockWait.NOWAIT);
  }

  /**
   * {@code FOR UPDATE SKIP LOCKED}，常用于任务队列。
   *
   * @return 构建器本身
   */
  public SelectSqlBuilder forUpdateSkipLocked() {
    return lock(LockMode.FOR_UPDATE, LockWait.SKIP_LOCKED);
  }

  /**
   * {@code FOR SHARE}（MySQL 5.x 为 {@code LOCK IN SHARE MODE}）
   *
   * @return 构建器本身
   */
  public SelectSqlBuilder forShare() {
    return lock(LockMode.FOR_SHARE, LockWait.WAIT);
  }

  // ==================== 生成 ====================

  @Override
  public SqlFragment build() {
    final SqlBuffer out = new SqlBuffer();
    with.render(out);
    renderBody(out);
    orderBy.render(out, " ORDER BY ", ", ");
    limit.render(out, dialect);
    if (lockMode != null) {
      out.append(' ').append(dialect.makeLockClause(lockMode, lockWait));
    }
    return out.toFragment(dialect);
  }

  /**
   * 生成计数 SQL，不含 ORDER BY、LIMIT/OFFSET 与行锁。
   * <p>
   * 含 DISTINCT、GROUP BY、HAVING、UNION 或表达式列时包装为 {@code SELECT count(1) AS cnt FROM (原查询) AS t_count}，
   * 否则直接以 {@code count(1) AS cnt} 替换选择列。
   *
   * @return 计数 SQL 与参数
   */
  public SqlFragment buildCount() {
    final SqlBuffer out = new SqlBuffer();
    with.render(out);
    if (select.distinct || !groupBy.isEmpty() || !having.isEmpty() || !unions.isEmpty()
        || select.hasExpressionColumns) {
      out.append("SELECT count(1) AS cnt FROM (");
      renderBody(out);
      out.append(") AS t_count");
    } else {
      out.append("SELECT count(1) AS cnt");
      renderSources(out);
    }
    return out.toFragment(dialect);
  }

  private void renderBody(final SqlBuffer out) {
    select.render(out);
    renderSources(out);
    groupBy.render(out, " GROUP BY ", ", ");
    having.render(out, " HAVING ");
    unions.render(out, "", "");
  }

  private void renderSources(final SqlBuffer out) {
    from.render(out, " FROM ", ", ");
    joins.render(out, "", "");
    where.render(out, " WHERE ");
  }

  /**
   * 是否带 ORDER BY / LIMIT / 行锁（作为 UNION 成员时需要加括号）。
   */
  boolean hasTail() {
    return !orderBy.isEmpty() || limit.isSet() || lockMode != null;
  }

  @Override
  public String toString() {
    return Builders.describe(this);
  }

  // ==================== 子句状态 ====================

  @Override
  public SelectSqlBuilder self() {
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
  public SelectState selectState() {
    return select;
  }

  @Override
  public PartList fromState() {
    return from;
  }

  @Override
  public PartList joinState() {
    return joins;
  }

  @Override
  public ConditionList whereState() {
    return where;
  }

  @Override
  public PartList groupByState() {
    return groupBy;
  }

  @Override
  public ConditionList havingState() {
    return having;
  }

  @Override
  public PartList unionState() {
    return unions;
  }

  @Override
  public PartList orderByState() {
    return orderBy;
  }

  @Override
  public LimitState limitState() {
    return limit;
  }
}
