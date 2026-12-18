// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * 窗口函数的 {@code OVER (...)} 规格构建器。
 * <p>
 * {@code partitionBy}、{@code orderByAsc}、{@code orderByDesc} 的列名按标识符校验；
 * {@code partitionByRaw}、{@code orderByRaw}、{@code frameRaw} 原样拼接，只能传入可信字符串。
 * <pre>{@code
 * WindowSpec w = WindowSpec.over().partitionBy("dept_id").orderByDesc("salary");
 * builder.columnOverRaw("ROW_NUMBER()", w, "rn");
 * // ROW_NUMBER() OVER (PARTITION BY dept_id ORDER BY salary DESC) AS rn
 * }</pre>
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public final class WindowSpec {

  private final List<String> partitions = new ArrayList<>();
  private final List<String> orders = new ArrayList<>();
  private String frame;

  private WindowSpec() {
  }

  /**
   * 创建空的窗口规格，渲染为 {@code OVER ()}。
   *
   * @return 窗口规格
   */
  public static WindowSpec over() {
    return new WindowSpec();
  }

  /**
   * 添加 PARTITION BY 列。
   *
   * @param columns 列名
   * @return 当前对象
   */
  public WindowSpec partitionBy(final String... columns) {
    for (String c : columns) {
      partitions.add(SqlBuilderUtils.requireIdentifier(c));
    }
    return this;
  }

  /**
   * 添加 PARTITION BY 原始表达式（原样拼接，只能传入可信字符串）。
   *
   * @param expressions 分区表达式
   * @return 当前对象
   */
  public WindowSpec partitionByRaw(final String... expressions) {
    for (String e : expressions) {
      partitions.add(Conditions.requireText(e, "partition expression"));
    }
    return this;
  }

  /**
   * 添加 ORDER BY 原始表达式（原样拼接，可含 ASC/DESC，只能传入可信字符串）。
   *
   * @param expressions 排序表达式
   * @return 当前对象
   */
  public WindowSpec orderByRaw(final String... expressions) {
    for (String e : expressions) {
      orders.add(Conditions.requireText(e, "order expression"));
    }
    return this;
  }

  /**
   * 添加升序排序列。
   *
   * @param columns 列名
   * @return 当前对象
   */
  public WindowSpec orderByAsc(final String... columns) {
    for (String c : columns) {
      orders.add(SqlBuilderUtils.requireIdentifier(c) + " ASC");
    }
    return this;
  }

  /**
   * 添加降序排序列。
   *
   * @param columns 列名
   * @return 当前对象
   */
  public WindowSpec orderByDesc(final String... columns) {
    for (String c : columns) {
      orders.add(SqlBuilderUtils.requireIdentifier(c) + " DESC");
    }
    return this;
  }

  /**
   * 设置窗口帧（原样拼接，只能传入可信字符串），如 {@code ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW}。
   *
   * @param frameClause 窗口帧子句
   * @return 当前对象
   */
  public WindowSpec frameRaw(final String frameClause) {
    this.frame = Conditions.requireText(Objects.requireNonNull(frameClause, "frameClause"), "frame");
    return this;
  }

  /**
   * 渲染为 {@code OVER (...)}。
   *
   * @return SQL 片段
   */
  public String toSql() {
    final StringBuilder sb = new StringBuilder("OVER (");
    boolean hasPart = false;
    if (!partitions.isEmpty()) {
      sb.append("PARTITION BY ").append(String.join(", ", partitions));
      hasPart = true;
    }
    if (!orders.isEmpty()) {
      if (hasPart) {
        sb.append(' ');
      }
      sb.append("ORDER BY ").append(String.join(", ", orders));
      hasPart = true;
    }
    if (frame != null) {
      if (hasPart) {
        sb.append(' ');
      }
      sb.append(frame);
    }
    return sb.append(')').toString();
  }

  @Override
  public String toString() {
    return toSql();
  }
}
