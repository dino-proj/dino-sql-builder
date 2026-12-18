// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.SqlBuilder;

/**
 * 构建器公共工具（内部使用）。
 */
final class Builders {

  private Builders() {
  }

  /**
   * toString 不抛异常：无效状态时返回原因说明。
   */
  static String describe(final SqlBuilder builder) {
    try {
      return builder.build().sql();
    } catch (RuntimeException e) {
      return builder.getClass().getSimpleName() + " <invalid: " + e.getMessage() + ">";
    }
  }

  static int requireLimit(final int limit) {
    if (limit <= 0) {
      throw new IllegalArgumentException("limit must be positive, got: " + limit);
    }
    return limit;
  }
}
