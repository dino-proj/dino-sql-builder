// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 不可变的 SQL 片段：SQL 文本 + 按占位符顺序排列的参数。
 *
 * @param sql SQL 文本
 * @param params 参数（不可变，允许 null 元素）
 * @author Cody Lu
 * @since 2026-12-17
 */
public record SqlFragment(String sql, List<Object> params) implements SqlBuilder {

  /**
   * 创建片段，参数会被复制为不可变列表。
   *
   * @param sql SQL 文本
   * @param params 参数
   */
  public SqlFragment {
    Objects.requireNonNull(sql, "sql");
    params = params == null || params.isEmpty() ? List.of() : Collections.unmodifiableList(new ArrayList<>(params));
  }

  /**
   * 创建片段。
   *
   * @param sql SQL 文本
   * @param params 参数
   * @return 片段
   */
  public static SqlFragment of(final String sql, final Object... params) {
    return new SqlFragment(sql, params == null ? List.of() : Arrays.asList(params));
  }

  @Override
  public SqlFragment build() {
    return this;
  }
}
