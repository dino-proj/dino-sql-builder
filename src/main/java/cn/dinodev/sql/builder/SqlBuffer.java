// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * 渲染缓冲区：SQL 文本与参数在同一处按顺序追加，保证占位符与参数一一对应。
 */
final class SqlBuffer {

  /** 当前线程正在渲染的子构建器（按引用比较），用于检测循环引用。 */
  private static final ThreadLocal<Set<SqlBuilder>> RENDERING =
      ThreadLocal.withInitial(() -> Collections.newSetFromMap(new IdentityHashMap<>()));

  private final StringBuilder sql = new StringBuilder(128);
  private final List<Object> params = new ArrayList<>();

  SqlBuffer append(final CharSequence text) {
    sql.append(text);
    return this;
  }

  SqlBuffer append(final char c) {
    sql.append(c);
    return this;
  }

  SqlBuffer append(final String expr, final List<Object> exprParams) {
    sql.append(expr);
    params.addAll(exprParams);
    return this;
  }

  /**
   * 渲染并嵌入另一个构建器：子查询在外层 build 时才生成（延迟求值）。
   */
  SqlBuffer embed(final SqlBuilder builder) {
    final Set<SqlBuilder> active = RENDERING.get();
    if (!active.add(builder)) {
      throw new IllegalStateException("Circular sub query reference: " + builder.getClass().getSimpleName());
    }
    final SqlFragment fragment;
    try {
      fragment = builder.build();
    } finally {
      active.remove(builder);
    }
    final int placeholders = SqlBuilderUtils.countPlaceholders(fragment.sql());
    if (placeholders != fragment.params().size()) {
      throw new IllegalArgumentException("Sub query has " + placeholders + " placeholder(s) but "
          + fragment.params().size() + " parameter(s): " + fragment.sql());
    }
    sql.append(fragment.sql());
    params.addAll(fragment.params());
    return this;
  }

  SqlFragment toFragment() {
    return new SqlFragment(sql.toString(), params);
  }

  SqlFragment toFragment(final Dialect dialect) {
    if (params.size() > dialect.maxBindParameters()) {
      throw new IllegalStateException("Statement has " + params.size() + " bind parameters, exceeding the "
          + dialect.getDialectName() + " limit of " + dialect.maxBindParameters());
    }
    return toFragment();
  }
}
