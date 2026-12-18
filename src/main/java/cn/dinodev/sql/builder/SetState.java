// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * INSERT / UPDATE 的列赋值状态。column 为 null 表示 UPDATE 的原始赋值表达式。
 */
final class SetState {

  private record Entry(String column, SqlPart value) {
  }

  private final List<Entry> entries = new ArrayList<>();
  private final Set<String> columns = new HashSet<>();

  void add(final String column, final SqlPart value) {
    // 去掉引号并忽略大小写比较，防止 "col" 与 col 绕过重复检查
    if (!columns.add(column.replace("\"", "").replace("`", "").toLowerCase(java.util.Locale.ROOT))) {
      throw new IllegalArgumentException("Column assigned more than once: " + column);
    }
    entries.add(new Entry(column, value));
  }

  boolean isEmpty() {
    return entries.isEmpty();
  }

  List<String> columns() {
    final List<String> list = new ArrayList<>(entries.size());
    for (Entry e : entries) {
      list.add(e.column);
    }
    return list;
  }

  /**
   * 渲染 {@code (c1, c2) VALUES (v1, v2)}。
   */
  void renderInsert(final SqlBuffer out) {
    out.append(" (").append(String.join(", ", columns())).append(") VALUES (");
    for (int i = 0; i < entries.size(); i++) {
      if (i > 0) {
        out.append(", ");
      }
      entries.get(i).value.render(out);
    }
    out.append(')');
  }

  /**
   * 渲染 {@code SET c1 = v1, raw, ...}。
   */
  void renderUpdate(final SqlBuffer out) {
    out.append(" SET ");
    for (int i = 0; i < entries.size(); i++) {
      if (i > 0) {
        out.append(", ");
      }
      final Entry e = entries.get(i);
      out.append(e.column).append(" = ");
      e.value.render(out);
    }
  }
}
