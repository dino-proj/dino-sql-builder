// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.testutil;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * SQL 构建结果断言：比较 SQL 与参数，并校验占位符数量与参数数量一致。
 */
public final class SqlAssert {

  private SqlAssert() {
  }

  /**
   * @param builder 构建器
   * @param expectedSql 期望 SQL
   * @param expectedParams 期望参数（按顺序）
   */
  public static void assertSql(SqlBuilder builder, String expectedSql, Object... expectedParams) {
    assertFragment(builder.build(), expectedSql, expectedParams);
  }

  /**
   * @param fragment 片段
   * @param expectedSql 期望 SQL
   * @param expectedParams 期望参数
   */
  public static void assertFragment(SqlFragment fragment, String expectedSql, Object... expectedParams) {
    assertEquals(expectedSql, fragment.sql());
    assertEquals(Arrays.asList(expectedParams), fragment.params(), "params of: " + fragment.sql());
    assertEquals(SqlBuilderUtils.countPlaceholders(fragment.sql()), fragment.params().size(),
        "placeholder count of: " + fragment.sql());
  }
}
