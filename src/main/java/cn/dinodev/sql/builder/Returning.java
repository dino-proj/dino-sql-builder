// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.List;

import cn.dinodev.sql.dialect.Dialect;

/**
 * RETURNING 子句状态。
 */
final class Returning {

  private final List<String> columns = new ArrayList<>();

  void add(final Dialect dialect, final String... cols) {
    if (!dialect.supportsReturning()) {
      throw new UnsupportedOperationException(dialect.getDialectName() + " does not support RETURNING");
    }
    if (cols == null || cols.length == 0) {
      throw new IllegalArgumentException("RETURNING columns cannot be empty");
    }
    for (String col : cols) {
      columns.add(Conditions.selectColumn(dialect, col));
    }
  }

  void render(final SqlBuffer out) {
    if (!columns.isEmpty()) {
      out.append(" RETURNING ").append(String.join(", ", columns));
    }
  }
}
