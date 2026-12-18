// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.List;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * {@code CASE WHEN ... THEN ... ELSE ... END} 表达式。
 * <p>
 * 条件 {@link #when(String, Oper, Object)} 的列名按标识符校验；结果值默认参数绑定（{@link #then(Object)}、
 * {@link #orElse(Object)}），列使用 {@link #thenColumn(String)}、{@link #orElseColumn(String)}。
 * 名称以 {@code Raw} 结尾的方法原样拼接，只能传入可信字符串。可用于 {@code column(SqlBuilder, alias)}、
 * {@code orderBy(SqlBuilder, asc)} 与 {@code setQuery(column, SqlBuilder)}。
 * <pre>{@code
 * CaseWhen.create().when("score", Oper.GTE, 90).then("A").when("score", Oper.GTE, 60).then("B").orElse("C");
 * // CASE WHEN score >= ? THEN ? WHEN score >= ? THEN ? ELSE ? END
 * }</pre>
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public final class CaseWhen implements SqlBuilder {

  private final List<SqlPart> parts = new ArrayList<>();
  private boolean pendingWhen;
  private boolean hasBranch;
  private boolean hasElse;

  private CaseWhen() {
  }

  /**
   * @return 新的 CASE 表达式
   */
  public static CaseWhen create() {
    return new CaseWhen();
  }

  /**
   * 添加 WHEN {@code column op value} 条件，之后必须调用 then 系列方法。不支持 REGEXP（与方言相关）。
   *
   * @param column 列名
   * @param op 操作符
   * @param value 值
   * @return 当前对象
   */
  public CaseWhen when(final String column, final Oper op, final Object value) {
    if (op == Oper.REGEXP || op == Oper.NOT_REGEXP) {
      throw new IllegalArgumentException("REGEXP is dialect specific, use whenRaw(...) instead");
    }
    final SqlPart part = Conditions.compare(null, SqlBuilderUtils.requireIdentifier(column), op, value);
    if (part == null) {
      throw new IllegalArgumentException("WHEN condition for " + column + " is empty");
    }
    final SqlBuffer buf = new SqlBuffer();
    part.render(buf);
    final SqlFragment f = buf.toFragment();
    return whenRaw(f.sql(), f.params().toArray());
  }

  /**
   * 添加原始 WHEN 条件（原样拼接，只能传入可信字符串），之后必须调用 then 系列方法。
   *
   * @param condition 条件表达式，{@code ?} 数量须与参数一致
   * @param params 条件参数
   * @return 当前对象
   */
  public CaseWhen whenRaw(final String condition, final Object... params) {
    if (pendingWhen) {
      throw new IllegalStateException("Previous WHEN has no THEN");
    }
    if (hasElse) {
      throw new IllegalStateException("WHEN cannot follow ELSE");
    }
    parts.add(SqlPart.of(" WHEN " + Conditions.requireText(condition, "WHEN condition"), params));
    pendingWhen = true;
    return this;
  }

  /**
   * 当前分支的结果值（参数绑定）。
   *
   * @param value 结果值
   * @return 当前对象
   */
  public CaseWhen then(final Object value) {
    return addThen(SqlPart.of(" THEN ?", value));
  }

  /**
   * 当前分支的结果表达式（原样拼接）。
   *
   * @param expression 结果表达式
   * @return 当前对象
   */
  public CaseWhen thenRaw(final String expression) {
    return addThen(SqlPart.of(" THEN " + Conditions.requireText(expression, "THEN expression")));
  }

  /**
   * THEN 列值。
   *
   * @param column 列名
   * @return 当前对象
   */
  public CaseWhen thenColumn(final String column) {
    return addThen(SqlPart.of(" THEN " + SqlBuilderUtils.requireIdentifier(column)));
  }

  /**
   * ELSE 结果值（参数绑定）。
   *
   * @param value 结果值
   * @return 当前对象
   */
  public CaseWhen orElse(final Object value) {
    return addElse(SqlPart.of(" ELSE ?", value));
  }

  /**
   * ELSE 结果表达式（原样拼接）。
   *
   * @param expression 结果表达式
   * @return 当前对象
   */
  public CaseWhen orElseRaw(final String expression) {
    return addElse(SqlPart.of(" ELSE " + Conditions.requireText(expression, "ELSE expression")));
  }

  /**
   * ELSE 列值。
   *
   * @param column 列名
   * @return 当前对象
   */
  public CaseWhen orElseColumn(final String column) {
    return addElse(SqlPart.of(" ELSE " + SqlBuilderUtils.requireIdentifier(column)));
  }

  private CaseWhen addThen(final SqlPart part) {
    if (!pendingWhen) {
      throw new IllegalStateException("THEN must follow WHEN");
    }
    parts.add(part);
    pendingWhen = false;
    hasBranch = true;
    return this;
  }

  private CaseWhen addElse(final SqlPart part) {
    if (pendingWhen || !hasBranch) {
      throw new IllegalStateException("ELSE must follow a complete WHEN ... THEN branch");
    }
    if (hasElse) {
      throw new IllegalStateException("ELSE already set");
    }
    parts.add(part);
    hasElse = true;
    return this;
  }

  @Override
  public SqlFragment build() {
    if (!hasBranch || pendingWhen) {
      throw new IllegalStateException("CASE expression requires at least one complete WHEN ... THEN branch");
    }
    final SqlBuffer out = new SqlBuffer().append("CASE");
    for (SqlPart part : parts) {
      part.render(out);
    }
    return out.append(" END").toFragment();
  }

  @Override
  public String toString() {
    try {
      return build().sql();
    } catch (IllegalStateException e) {
      return "CASE <incomplete>";
    }
  }
}
