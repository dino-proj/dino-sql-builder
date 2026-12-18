// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * 可渲染的 SQL 片段。所有子句状态都由 SqlPart 组成，渲染时 SQL 与参数同步写入 {@link SqlBuffer}。
 */
@FunctionalInterface
interface SqlPart {

  void render(SqlBuffer out);

  /**
   * 表达式 + 参数。占位符数量必须与参数数量一致，否则立即抛出异常。
   */
  static SqlPart of(final String expr, final Object... params) {
    final List<Object> list = params == null || params.length == 0 ? List.of()
        : Collections.unmodifiableList(Arrays.asList(params.clone()));
    final int placeholders = SqlBuilderUtils.countPlaceholders(expr);
    if (placeholders != list.size()) {
      throw new IllegalArgumentException("Expression has " + placeholders + " placeholder(s) but " + list.size()
          + " parameter(s) were given: " + expr
          + (placeholders > list.size() ? " (write '??' for a literal '?' operator, e.g. PostgreSQL jsonb ??)" : ""));
    }
    return out -> out.append(expr, list);
  }

  /**
   * 包裹另一个构建器，渲染时才生成其 SQL。
   */
  static SqlPart wrap(final String prefix, final SqlBuilder inner, final String suffix) {
    Objects.requireNonNull(inner, "sub query cannot be null");
    return out -> out.append(prefix).embed(inner).append(suffix);
  }
}
