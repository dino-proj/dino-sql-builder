// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

/**
 * SELECT 列状态。
 */
final class SelectState {

  final PartList columns = new PartList();
  boolean distinct;
  boolean hasExpressionColumns;

  void render(final SqlBuffer out) {
    out.append(distinct ? "SELECT DISTINCT " : "SELECT ");
    if (columns.isEmpty()) {
      out.append('*');
    } else {
      columns.render(out, "", ", ");
    }
  }
}
