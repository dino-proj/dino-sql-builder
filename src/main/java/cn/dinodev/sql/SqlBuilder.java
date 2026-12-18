// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql;

/**
 * SQL 构建器接口。
 * <p>
 * {@link #build()} 一次性生成不可变的 SQL 与参数；其余方法都由它派生，因此 SQL 与参数始终一致。
 * 构建器本身是可变且非线程安全的，{@link SqlFragment} 是不可变的，可以缓存或跨线程传递。
 *
 * @author Cody Lu
 * @since 2022-03-07
 */
public interface SqlBuilder {

  /**
   * 生成 SQL 与参数。
   *
   * @return 不可变的 SQL 片段
   */
  SqlFragment build();

  /**
   * @return 生成的 SQL（等价于 {@code build().sql()}）
   */
  default String getSql() {
    return build().sql();
  }

  /**
   * @return 按占位符顺序排列的参数（等价于 {@code build().params()}）
   */
  default Object[] getParams() {
    return build().params().toArray();
  }

  /**
   * @return 参数个数
   */
  default int getParamCount() {
    return build().params().size();
  }
}
