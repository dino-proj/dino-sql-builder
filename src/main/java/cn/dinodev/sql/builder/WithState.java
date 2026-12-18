// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

/**
 * WITH（CTE）状态。
 */
final class WithState {

  final PartList ctes = new PartList();
  boolean recursive;

  void render(final SqlBuffer out) {
    if (!ctes.isEmpty()) {
      ctes.render(out, recursive ? "WITH RECURSIVE " : "WITH ", ",\n");
      out.append('\n');
    }
  }
}
