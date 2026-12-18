// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

/**
 * MariaDB JSON 方言。MariaDB 的 JSON 是 LONGTEXT 的别名，不支持 {@code CAST(? AS JSON)}，写入值改用
 * {@code JSON_EXTRACT(?, '$')} 按 JSON 文本解析；其余函数与 MySQL 相同。
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public class MariaDBJsonDialect extends MysqlJsonDialect {

  private static final MariaDBJsonDialect INSTANCE = new MariaDBJsonDialect();

  private MariaDBJsonDialect() {
  }

  /**
   * @return 单例
   */
  public static MariaDBJsonDialect getInstance() {
    return INSTANCE;
  }

  @Override
  public String getDialectName() {
    return "mariadb";
  }

  @Override
  protected String jsonValue() {
    return "JSON_EXTRACT(?, '$')";
  }
}
