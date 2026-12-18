// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.testutil;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;

import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.dialect.MysqlDialect;
import cn.dinodev.sql.dialect.PostgreSQLDialect;
import cn.dinodev.sql.naming.NamingConversion;

/**
 * 测试用方言工厂，基于动态代理模拟 {@link DatabaseMetaData}。
 */
public final class Dialects {

  private Dialects() {
  }

  /**
   * 模拟数据库元数据，仅实现产品名和主版本号。
   *
   * @param productName 产品名
   * @param majorVersion 主版本号
   * @return 元数据
   */
  public static DatabaseMetaData metaData(String productName, int majorVersion) {
    return metaData(productName, majorVersion + ".0.0");
  }

  /**
   * 模拟数据库元数据，主/次版本号从版本串前两段解析。
   *
   * @param productName 产品名
   * @param productVersion 版本串，如 {@code 5.5.5-10.6.12-MariaDB}；含 {@code <null>} 时版本串返回 null
   * @return 元数据
   */
  public static DatabaseMetaData metaData(String productName, String productVersion) {
    final String[] parts = productVersion.split("[.-]");
    return (DatabaseMetaData) Proxy.newProxyInstance(Dialects.class.getClassLoader(),
        new Class<?>[] { DatabaseMetaData.class }, (proxy, method, args) -> switch (method.getName()) {
          case "getDatabaseProductName" -> productName;
          case "getDatabaseProductVersion" -> productVersion.contains("<null>") ? null : productVersion;
          case "getDatabaseMajorVersion" -> Integer.parseInt(parts[0]);
          case "getDatabaseMinorVersion" -> parts[1].startsWith("<") ? 0 : Integer.parseInt(parts[1]);
          default -> throw new UnsupportedOperationException(method.getName());
        });
  }

  /**
   * 模拟只返回元数据的连接。
   *
   * @param productName 产品名
   * @param majorVersion 主版本号
   * @return 连接
   */
  public static Connection connection(String productName, int majorVersion) {
    final DatabaseMetaData md = metaData(productName, majorVersion);
    return (Connection) Proxy.newProxyInstance(Dialects.class.getClassLoader(), new Class<?>[] { Connection.class },
        (proxy, method, args) -> {
          if ("getMetaData".equals(method.getName())) {
            return md;
          }
          throw new UnsupportedOperationException(method.getName());
        });
  }

  /** @return MySQL 8 方言 */
  public static Dialect mysql() {
    return mysql(8);
  }

  /**
   * @param major 主版本号
   * @return MySQL 方言
   */
  public static Dialect mysql(int major) {
    return new MysqlDialect(major, NamingConversion.ofNop());
  }

  /** @return PostgreSQL 16 方言 */
  public static Dialect postgres() {
    return postgres(16);
  }

  /**
   * @param major 主版本号
   * @return PostgreSQL 方言
   */
  public static Dialect postgres(int major) {
    return new PostgreSQLDialect(major, NamingConversion.ofNop());
  }
}
