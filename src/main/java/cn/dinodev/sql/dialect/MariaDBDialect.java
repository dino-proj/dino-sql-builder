// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.naming.NamingConversion;
import cn.dinodev.sql.utils.SqlBuilderUtils;

/**
 * MariaDB 方言。语法大体与 MySQL 相同，差异在于版本号体系与部分能力：
 * <ul>
 *   <li>CTE：10.2+；</li>
 *   <li>行锁：共享锁始终为 {@code LOCK IN SHARE MODE}；{@code NOWAIT} 10.3+，{@code SKIP LOCKED} 10.6+；</li>
 *   <li>序列：10.3+，{@code SELECT NEXTVAL(seq)}；</li>
 *   <li>JSON 写入值使用 {@code JSON_EXTRACT(?, '$')}（不支持 {@code CAST AS JSON}）；</li>
 *   <li>RETURNING 只支持 INSERT / DELETE，不支持 UPDATE，为避免误用统一视为不支持。</li>
 * </ul>
 * 主版本号为 0 时按最新版本能力处理。
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public class MariaDBDialect extends MysqlDialect {

  // MySQL 驱动连接 MariaDB 时版本形如 5.5.5-10.6.12-MariaDB
  private static final Pattern VERSION = Pattern.compile("(?:^|-)(\\d+)\\.(\\d+)[.\\d]*-MariaDB",
      Pattern.CASE_INSENSITIVE);

  static boolean isMariaDbVersion(final String version) {
    return version != null && version.toLowerCase(Locale.ENGLISH).contains("mariadb");
  }

  static int[] parseVersion(final String version) {
    if (version == null) {
      return null;
    }
    final Matcher m = VERSION.matcher(version);
    return m.find() ? new int[] { Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) } : null;
  }

  private final int minorVersion;

  /**
   * 创建 MariaDB 方言（次版本号未知，按 x.0 处理）。
   *
   * @param majorVersion 主版本号，如 10、11；0 表示未知
   * @param naming 命名转换，null 时不转换
   */
  public MariaDBDialect(final int majorVersion, final NamingConversion naming) {
    this(majorVersion, 0, naming);
  }

  /**
   * 创建 MariaDB 方言。
   *
   * @param majorVersion 主版本号，如 10、11；0 表示未知
   * @param minorVersion 次版本号，如 10.6 中的 6
   * @param naming 命名转换，null 时不转换
   */
  public MariaDBDialect(final int majorVersion, final int minorVersion, final NamingConversion naming) {
    super(majorVersion, naming);
    this.minorVersion = minorVersion;
  }

  private boolean atLeast(final int major, final int minor) {
    final int m = getMajorVersion();
    return m == 0 || m > major || m == major && minorVersion >= minor;
  }

  @Override
  public String getDialectName() {
    return "mariadb";
  }

  @Override
  public String makeLockClause(final LockMode mode, final LockWait wait) {
    final LockWait w = wait == null ? LockWait.WAIT : wait;
    if (w == LockWait.NOWAIT && !atLeast(10, 3)) {
      throw new UnsupportedOperationException("NOWAIT requires MariaDB 10.3+");
    }
    if (w == LockWait.SKIP_LOCKED && !atLeast(10, 6)) {
      throw new UnsupportedOperationException("SKIP LOCKED requires MariaDB 10.6+");
    }
    final String base = mode == LockMode.FOR_SHARE ? "LOCK IN SHARE MODE" : "FOR UPDATE";
    return switch (w) {
      case NOWAIT -> base + " NOWAIT";
      case SKIP_LOCKED -> base + " SKIP LOCKED";
      default -> base;
    };
  }

  @Override
  public String getSequenceNextValSql(final String sequenceName) {
    if (!supportsSequence()) {
      throw new UnsupportedOperationException("Sequences require MariaDB 10.3+");
    }
    return "SELECT NEXTVAL(" + quoteIdentifier(SqlBuilderUtils.requireIdentifier(sequenceName)) + ")";
  }

  @Override
  public JsonDialect jsonDialect() {
    return MariaDBJsonDialect.getInstance();
  }

  @Override
  public boolean supportsSequence() {
    return atLeast(10, 3);
  }

  @Override
  public boolean supportsCte() {
    return atLeast(10, 2);
  }
}
