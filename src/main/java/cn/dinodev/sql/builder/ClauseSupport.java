// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import java.util.function.Consumer;

import cn.dinodev.sql.dialect.Dialect;

/**
 * 子句接口的公共基础。
 *
 * @param <T> 具体的构建器类型
 * @author Cody Lu
 * @since 2024-11-23
 */
public interface ClauseSupport<T> {

  /**
   * @return 当前构建器（用于链式调用）
   */
  T self();

  /**
   * @return 数据库方言
   */
  Dialect dialect();

  /**
   * 条件为 true 时执行一段构建逻辑，替代各类 {@code xxxIf(boolean, ...)} 方法。
   * <pre>{@code
   * builder.when(onlyVip, b -> b.eq("level", "VIP").orderByDesc("score"));
   * }</pre>
   *
   * @param condition 条件
   * @param action 构建逻辑
   * @return 构建器本身
   */
  default T when(final boolean condition, final Consumer<? super T> action) {
    if (condition) {
      action.accept(self());
    }
    return self();
  }
}
