// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

/**
 * LIMIT / OFFSET 子句。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-12-01
 */
public interface LimitClause<T> extends ClauseSupport<T> {

  /**
   * 内部状态，仅供本包使用。
   *
   * @return LIMIT 状态
   */
  LimitState limitState();

  /**
   * 限制返回行数。
   *
   * @param limit 行数，必须大于 0
   * @return 构建器本身
   */
  default T limit(final int limit) {
    if (limit <= 0) {
      throw new IllegalArgumentException("limit must be positive, got: " + limit);
    }
    limitState().limit = limit;
    return self();
  }

  /**
   * 限制返回行数并跳过 offset 行。
   *
   * @param limit 行数，必须大于 0
   * @param offset 偏移量，不能为负
   * @return 构建器本身
   */
  default T limit(final int limit, final long offset) {
    limit(limit);
    return offset(offset);
  }

  /**
   * 跳过 offset 行。
   *
   * @param offset 偏移量，不能为负
   * @return 构建器本身
   */
  default T offset(final long offset) {
    if (offset < 0) {
      throw new IllegalArgumentException("offset cannot be negative, got: " + offset);
    }
    limitState().offset = offset;
    return self();
  }

  /**
   * 按页码分页（页码从 1 开始）。
   *
   * @param page 页码，从 1 开始
   * @param pageSize 每页行数
   * @return 构建器本身
   */
  default T page(final int page, final int pageSize) {
    if (page < 1) {
      throw new IllegalArgumentException("page must be >= 1, got: " + page);
    }
    return limit(pageSize, (long) (page - 1) * pageSize);
  }
}
