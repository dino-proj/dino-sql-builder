// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import cn.dinodev.sql.dialect.Dialect;

/**
 * LIMIT / OFFSET 状态。
 */
final class LimitState {

  int limit;
  long offset;

  boolean isSet() {
    return limit > 0 || offset > 0;
  }

  void render(final SqlBuffer out, final Dialect dialect) {
    if (isSet()) {
      out.append(' ').append(dialect.limitOffset(limit, offset));
    }
  }
}
