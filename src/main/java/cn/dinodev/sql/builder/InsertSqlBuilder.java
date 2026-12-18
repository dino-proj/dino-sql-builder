// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;

/**
 * INSERT 语句构建器，支持三种互斥的取值方式：
 * <ol>
 *   <li>逐列赋值：{@code set(...)} / {@code setRaw(...)} 等，生成单行 VALUES；</li>
 *   <li>批量插入：{@code columns(...)} + 多次 {@code values(...)}；</li>
 *   <li>INSERT ... SELECT：{@code columns(...)} + {@code select(query)}。</li>
 * </ol>
 * 另支持 upsert 与 {@code RETURNING}。
 *
 * @author Cody Lu
 * @since 2024-12-04
 */
public final class InsertSqlBuilder implements SqlBuilder, WithClause<InsertSqlBuilder>,
    SetClause<InsertSqlBuilder> {

  private final Dialect dialect;
  private final String table;
  private final WithState with = new WithState();
  private final SetState sets = new SetState();
  private final Returning returning = new Returning();
  private final List<String> batchColumns = new ArrayList<>();
  private final List<Object[]> rows = new ArrayList<>();
  private SqlBuilder selectQuery;
  private boolean upsert;
  private List<String> conflictColumns = List.of();
  private List<String> updateColumns;

  private InsertSqlBuilder(final Dialect dialect, final String table) {
    this.dialect = Objects.requireNonNull(dialect, "dialect");
    this.table = Conditions.table(dialect, table, null);
  }

  /**
   * 创建 INSERT 构建器。
   *
   * @param dialect 方言
   * @param table 表名
   * @return 构建器
   */
  public static InsertSqlBuilder create(final Dialect dialect, final String table) {
    return new InsertSqlBuilder(dialect, table);
  }

  /**
   * 指定批量插入或 INSERT ... SELECT 的列。
   *
   * @param columns 列名
   * @return 构建器本身
   */
  public InsertSqlBuilder columns(final String... columns) {
    if (columns == null || columns.length == 0) {
      throw new IllegalArgumentException("columns cannot be empty");
    }
    for (String column : columns) {
      batchColumns.add(Conditions.column(dialect, column));
    }
    return this;
  }

  /**
   * 添加一行，值的个数必须与 {@link #columns(String...)} 一致。
   *
   * @param row 一行的值
   * @return 构建器本身
   */
  public InsertSqlBuilder values(final Object... row) {
    if (batchColumns.isEmpty()) {
      throw new IllegalStateException("columns(...) must be called before values(...)");
    }
    if (row == null || row.length != batchColumns.size()) {
      throw new IllegalArgumentException(
          "Expected " + batchColumns.size() + " values but got " + (row == null ? 0 : row.length));
    }
    rows.add(row.clone());
    return this;
  }

  /**
   * 添加多行。
   *
   * @param valueRows 多行值
   * @return 构建器本身
   */
  public InsertSqlBuilder values(final Collection<? extends Object[]> valueRows) {
    valueRows.forEach(this::values);
    return this;
  }

  /**
   * {@code INSERT INTO t (cols) SELECT ...}，生成时才求值。
   *
   * @param query 查询
   * @return 构建器本身
   */
  public InsertSqlBuilder select(final SqlBuilder query) {
    this.selectQuery = Objects.requireNonNull(query, "query");
    return this;
  }

  /**
   * 冲突时更新指定列（取本次插入的值）。updateColumns 为空时更新除冲突列外的全部插入列。
   * <ul>
   *   <li>PostgreSQL：{@code ON CONFLICT (cols) DO UPDATE SET col = EXCLUDED.col}</li>
   *   <li>MySQL：{@code ON DUPLICATE KEY UPDATE col = VALUES(col)}，冲突列由唯一键决定</li>
   * </ul>
   *
   * @param conflictColumns 冲突判定列
   * @param updateColumns 冲突时更新的列
   * @return 构建器本身
   */
  public InsertSqlBuilder onConflictDoUpdate(final List<String> conflictColumns, final String... updateColumns) {
    this.upsert = true;
    this.conflictColumns = Conditions.columns(dialect, conflictColumns);
    this.updateColumns = updateColumns.length == 0 ? null : Conditions.columns(dialect, List.of(updateColumns));
    return this;
  }

  /**
   * 冲突时忽略本次插入（PostgreSQL {@code ON CONFLICT DO NOTHING}；MySQL 以无副作用的 {@code ON DUPLICATE KEY UPDATE}
   * 实现，不会像 {@code INSERT IGNORE} 那样吞掉其他错误）。
   *
   * @param conflictColumns 冲突判定列，可为空
   * @return 构建器本身
   */
  public InsertSqlBuilder onConflictDoNothing(final String... conflictColumns) {
    this.upsert = true;
    this.conflictColumns = Conditions.columns(dialect, List.of(conflictColumns));
    this.updateColumns = List.of();
    return this;
  }

  /**
   * 是否为冲突时更新的 upsert（{@code ON CONFLICT ... DO UPDATE} / {@code ON DUPLICATE KEY UPDATE}）；
   * {@code DO NOTHING} 返回 false。
   *
   * @return 冲突时是否更新已有行
   */
  public boolean updatesOnConflict() {
    return upsert && (updateColumns == null || !updateColumns.isEmpty());
  }

  /**
   * {@code RETURNING columns}（PostgreSQL）。
   *
   * @param columns 返回列
   * @return 构建器本身
   * @throws UnsupportedOperationException 方言不支持时抛出
   */
  public InsertSqlBuilder returning(final String... columns) {
    returning.add(dialect, columns);
    return this;
  }

  @Override
  public SqlFragment build() {
    final boolean setMode = !sets.isEmpty();
    final boolean batchMode = !batchColumns.isEmpty();
    if (setMode == batchMode) {
      throw new IllegalStateException(setMode ? "set(...) cannot be mixed with columns(...)"
          : "INSERT requires set(...) or columns(...)");
    }
    if (batchMode && rows.isEmpty() == (selectQuery == null)) {
      throw new IllegalStateException("columns(...) requires exactly one of values(...) or select(...)");
    }
    // MySQL 只允许 INSERT INTO t (...) WITH ... SELECT ...
    final boolean leadingWith = dialect.supportsLeadingWithInInsert();
    if (!leadingWith && !with.ctes.isEmpty() && selectQuery == null) {
      throw new UnsupportedOperationException(
          dialect.getDialectName() + " only supports WITH in INSERT ... SELECT");
    }
    final SqlBuffer out = new SqlBuffer();
    if (leadingWith) {
      with.render(out);
    }
    out.append("INSERT INTO ").append(table);
    final List<String> insertColumns;
    if (setMode) {
      insertColumns = sets.columns();
      sets.renderInsert(out);
    } else {
      insertColumns = batchColumns;
      out.append(" (").append(String.join(", ", batchColumns)).append(')');
      if (selectQuery != null) {
        out.append(' ');
        if (!leadingWith) {
          with.render(out);
        }
        out.embed(selectQuery);
      } else {
        final String row = "(" + String.join(", ", Collections.nCopies(batchColumns.size(), "?")) + ")";
        out.append(" VALUES ");
        for (int i = 0; i < rows.size(); i++) {
          out.append(i == 0 ? "" : ", ").append(row, Arrays.asList(rows.get(i)));
        }
      }
    }
    if (upsert) {
      final List<String> updates;
      if (updateColumns != null) {
        updates = updateColumns;
      } else {
        updates = new ArrayList<>(insertColumns);
        updates.removeAll(conflictColumns);
      }
      out.append(' ').append(dialect.makeUpsert(insertColumns, conflictColumns, updates));
    }
    returning.render(out);
    return out.toFragment(dialect);
  }

  @Override
  public String toString() {
    return Builders.describe(this);
  }

  @Override
  public InsertSqlBuilder self() {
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
}
