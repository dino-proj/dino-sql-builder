// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.Range;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.utils.SqlBuilderUtils;
import cn.dinodev.sql.utils.StringUtils;

/**
 * WHERE / HAVING 条件的生成逻辑（内部使用）。
 */
final class Conditions {

  private Conditions() {
  }

  // ==================== 标识符校验 ====================

  /**
   * 校验列名 / 表名等标识符：只允许 {@code name}、{@code t.name} 及方言引号包裹的形式。
   */
  static String ident(final Dialect dialect, final String name, final String what) {
    final String text = requireText(name, what);
    try {
      return SqlBuilderUtils.requireIdentifier(text, dialect.identifierQuote());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Invalid " + what + " identifier: " + text
          + " (use the xxxRaw(...) variant for SQL expressions)", e);
    }
  }

  static String column(final Dialect dialect, final String column) {
    return ident(dialect, column, "column");
  }

  /**
   * 校验别名：单段标识符。
   */
  static String alias(final Dialect dialect, final String alias) {
    final String text = ident(dialect, alias, "alias");
    final char quote = dialect.identifierQuote();
    if (text.charAt(0) != quote && text.indexOf('.') >= 0) {
      throw new IllegalArgumentException("Invalid alias identifier: " + text);
    }
    return text;
  }

  /**
   * 校验表名并拼接可选别名。
   */
  static String table(final Dialect dialect, final String table, final String alias) {
    final String t = ident(dialect, table, "table");
    return alias == null ? t : t + " AS " + alias(dialect, alias);
  }

  /**
   * 校验 SELECT / RETURNING 列：标识符、{@code *} 或 {@code t.*}。
   */
  static String selectColumn(final Dialect dialect, final String column) {
    final String text = requireText(column, "column");
    if ("*".equals(text)) {
      return text;
    }
    if (text.endsWith(".*")) {
      return ident(dialect, text.substring(0, text.length() - 2), "column") + ".*";
    }
    return column(dialect, text);
  }

  static List<String> columns(final Dialect dialect, final Collection<String> columns) {
    final List<String> list = new ArrayList<>(columns.size());
    for (String c : columns) {
      list.add(column(dialect, c));
    }
    return list;
  }

  // ==================== 条件生成（返回 null 表示无条件） ====================

  static void add(final ConditionList list, final SqlPart part) {
    if (part != null) {
      list.add(true, part);
    }
  }

  static void raw(final ConditionList list, final String expr, final Object... params) {
    list.add(false, SqlPart.of(requireText(expr, "expression"), params));
  }

  static void subQuery(final ConditionList list, final String prefix, final SqlBuilder sub) {
    list.add(true, SqlPart.wrap(prefix, java.util.Objects.requireNonNull(sub, "sub query"), ")"));
  }

  /**
   * 将分组内的条件作为一个整体加入 list；分组为空时忽略，只有一个条件时不加括号。
   */
  static void group(final ConditionList list, final ConditionList inner) {
    if (inner.isEmpty()) {
      return;
    }
    if (inner.size() == 1) {
      list.add(inner.singleAtomic(), inner::renderBody);
      return;
    }
    list.add(true, out -> {
      out.append('(');
      inner.renderBody(out);
      out.append(')');
    });
  }

  /**
   * {@code FN(column)} 形式的聚合表达式，列名按标识符校验。
   */
  static String aggregate(final Dialect dialect, final String function, final String column) {
    return function + "(" + column(dialect, column) + ")";
  }

  /**
   * 生成比较条件；{@code expr} 必须是已校验的列名或内部生成的聚合表达式。
   */
  static SqlPart compare(final Dialect dialect, final String expr, final Oper op, final Object value) {
    java.util.Objects.requireNonNull(op, "op");
    return switch (op) {
      case IS_NULL, IS_NOT_NULL -> SqlPart.of(op.makeExpr(expr));
      case IN -> in(expr, toList(value), false);
      case NOT_IN -> in(expr, toList(value), true);
      case BETWEEN, NOT_BETWEEN -> between(expr, op, value);
      case REGEXP -> SqlPart.of(dialect.makeRegexpExpr(expr), requireValue(expr, op, value));
      case NOT_REGEXP -> SqlPart.of(dialect.makeNotRegexpExpr(expr), requireValue(expr, op, value));
      default -> {
        if (value == null && op == Oper.EQ) {
          yield SqlPart.of(Oper.IS_NULL.makeExpr(expr));
        } else if (value == null && op == Oper.NE) {
          yield SqlPart.of(Oper.IS_NOT_NULL.makeExpr(expr));
        } else {
          yield SqlPart.of(op.makeExpr(expr), requireValue(expr, op, value));
        }
      }
    };
  }

  static SqlPart in(final String column, final Collection<?> values, final boolean not) {
    if (values == null || values.isEmpty()) {
      return not ? null : SqlPart.of("1 = 0");
    }
    if (values.size() == 1) {
      return SqlPart.of((not ? Oper.NE : Oper.EQ).makeExpr(column), values.iterator().next());
    }
    final String marks = String.join(", ", Collections.nCopies(values.size(), "?"));
    return SqlPart.of((not ? Oper.NOT_IN : Oper.IN).makeExpr(column, marks), values.toArray());
  }

  static SqlPart between(final String column, final Oper op, final Object value) {
    final Object begin;
    final Object end;
    if (value instanceof Range<?> range) {
      begin = range.getBegin();
      end = range.getEnd();
    } else {
      final List<Object> values = toList(value);
      if (values == null || values.size() != 2) {
        throw new IllegalArgumentException(op + " requires a Range or exactly 2 values for column " + column);
      }
      begin = values.get(0);
      end = values.get(1);
    }
    final boolean not = op == Oper.NOT_BETWEEN;
    if (begin != null && end != null) {
      return SqlPart.of(op.makeExpr(column), begin, end);
    } else if (begin != null) {
      return SqlPart.of((not ? Oper.LT : Oper.GTE).makeExpr(column), begin);
    } else if (end != null) {
      return SqlPart.of((not ? Oper.GT : Oper.LTE).makeExpr(column), end);
    }
    return null;
  }

  static SqlPart like(final String column, final boolean not, final String prefix, final String value,
      final String suffix) {
    if (StringUtils.isBlank(value)) {
      return null;
    }
    return SqlPart.of(likeExpr(column, not, value), prefix + SqlBuilderUtils.escapeLike(value) + suffix);
  }

  static SqlPart likePattern(final String column, final boolean not, final String pattern) {
    if (StringUtils.isBlank(pattern)) {
      return null;
    }
    return SqlPart.of((not ? Oper.NOT_LIKE : Oper.LIKE).makeExpr(column), pattern);
  }

  static SqlPart someLike(final Dialect dialect, final String[] columns, final String prefix, final String value,
      final String suffix) {
    if (StringUtils.isBlank(value)) {
      return null;
    }
    requireColumns(columns);
    final String pattern = prefix + SqlBuilderUtils.escapeLike(value) + suffix;
    final StringBuilder sb = new StringBuilder("(");
    final Object[] params = new Object[columns.length];
    for (int i = 0; i < columns.length; i++) {
      if (i > 0) {
        sb.append(" OR ");
      }
      sb.append(likeExpr(column(dialect, columns[i]), false, value));
      params[i] = pattern;
    }
    return SqlPart.of(sb.append(')').toString(), params);
  }

  static SqlPart some(final Dialect dialect, final String[] columns, final Oper op, final Object value) {
    requireColumns(columns);
    final Oper effective;
    if (value == null && op == Oper.EQ) {
      effective = Oper.IS_NULL;
    } else if (value == null && op == Oper.NE) {
      effective = Oper.IS_NOT_NULL;
    } else {
      if (!op.isComparison()) {
        throw new IllegalArgumentException("some() only supports comparison and LIKE operators, got " + op);
      }
      requireValue("columns", op, value);
      effective = op;
    }
    final StringBuilder sb = new StringBuilder("(");
    final List<Object> params = new ArrayList<>();
    for (int i = 0; i < columns.length; i++) {
      if (i > 0) {
        sb.append(" OR ");
      }
      sb.append(effective.makeExpr(column(dialect, columns[i])));
      if (effective.hasValue()) {
        params.add(value);
      }
    }
    return SqlPart.of(sb.append(')').toString(), params.toArray());
  }

  private static String likeExpr(final String column, final boolean not, final String value) {
    return (not ? Oper.NOT_LIKE : Oper.LIKE).makeExpr(column)
        + (SqlBuilderUtils.needsLikeEscape(value) ? SqlBuilderUtils.LIKE_ESCAPE_CLAUSE : "");
  }

  static String requireText(final String text, final String name) {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException(name + " cannot be blank");
    }
    return text.trim();
  }

  private static void requireColumns(final String[] columns) {
    if (columns == null || columns.length == 0) {
      throw new IllegalArgumentException("columns cannot be empty");
    }
  }

  private static Object requireValue(final String column, final Oper op, final Object value) {
    if (value == null) {
      throw new IllegalArgumentException(
          "Operator " + op + " does not accept null value for " + column + ", use xxxIfNotNull() instead");
    }
    return value;
  }

  static List<Object> toList(final Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Collection<?> c) {
      return new ArrayList<>(c);
    }
    if (value.getClass().isArray()) {
      final int len = Array.getLength(value);
      final List<Object> list = new ArrayList<>(len);
      for (int i = 0; i < len; i++) {
        list.add(Array.get(value, i));
      }
      return list;
    }
    return Collections.singletonList(value);
  }
}
