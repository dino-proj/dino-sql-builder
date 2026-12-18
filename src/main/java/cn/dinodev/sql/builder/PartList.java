// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.List;

/**
 * 有序的 SQL 片段列表（列、表、JOIN、GROUP BY、ORDER BY、UNION 等）。
 */
final class PartList {

  private final List<SqlPart> parts = new ArrayList<>();

  void add(final SqlPart part) {
    parts.add(part);
  }

  boolean isEmpty() {
    return parts.isEmpty();
  }

  void render(final SqlBuffer out, final String prefix, final String separator) {
    if (parts.isEmpty()) {
      return;
    }
    out.append(prefix);
    for (int i = 0; i < parts.size(); i++) {
      if (i > 0) {
        out.append(separator);
      }
      parts.get(i).render(out);
    }
  }
}
