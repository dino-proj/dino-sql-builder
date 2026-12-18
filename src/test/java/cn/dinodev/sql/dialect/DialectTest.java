// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.dialect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.naming.NamingConversion;
import cn.dinodev.sql.naming.SnakeNamingConversion;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("数据库方言")
class DialectTest {

  private final Dialect mysql = Dialects.mysql();
  private final Dialect pg = Dialects.postgres();

  @Test
  @DisplayName("标识符引用：逐段加引号、转义内嵌引号、保留 * 与已引用部分")
  void quoting() {
    assertEquals("`t`.`user`", mysql.quoteIdentifier("t.user"));
    assertEquals("`a``b`", mysql.quoteIdentifier("a`b"));
    assertEquals("`t`.*", mysql.quoteIdentifier("t.*"));
    assertEquals("\"s\".\"tbl\"", pg.quoteIdentifier("s.tbl"));
    assertEquals("\"a\"\"b\"", pg.quoteIdentifier("a\"b"));
    assertEquals("\"x.y\".\"z\"", pg.quoteIdentifier("\"x.y\".z"));
  }

  @Test
  @DisplayName("LIMIT / OFFSET 与排序")
  void limitAndOrder() {
    assertEquals("LIMIT 10", mysql.limitOffset(10, 0));
    assertEquals("LIMIT 10 OFFSET 5", pg.limitOffset(10, 5));
    assertEquals("", pg.limitOffset(0, 0));
    assertEquals("", mysql.limitOffset(0, 0));
    assertEquals("a DESC NULLS FIRST", pg.makeOrderBy("a", false, NullsOrder.NULLS_FIRST));
    assertEquals("a ASC", mysql.makeOrderBy("a", true, NullsOrder.NONE));
  }

  @Test
  @DisplayName("类型转换、行锁、序列与 UUID")
  void functions() {
    assertEquals("CAST(price AS DECIMAL(10,2))", mysql.typeCast("price", "DECIMAL(10,2)"));
    assertEquals("price::numeric", pg.typeCast("price", "numeric"));
    assertEquals("FOR SHARE NOWAIT", pg.makeLockClause(LockMode.FOR_SHARE, LockWait.NOWAIT));
    assertEquals("FOR UPDATE", Dialects.mysql(0).makeLockClause(LockMode.FOR_UPDATE, null));
    assertEquals("SELECT nextval('seq''x')", pg.getSequenceNextValSql("seq'x"));
    assertThrows(UnsupportedOperationException.class, () -> mysql.getSequenceNextValSql("s"));
    assertEquals("SELECT UUID()", mysql.getSelectUuidSql());
    assertEquals("uuid_generate_v4()", Dialects.postgres(12).getUuidFunction());
    assertEquals("SELECT gen_random_uuid()", Dialects.postgres(13).getSelectUuidSql());
    assertEquals("uuidv7()", Dialects.postgres(18).getUuidFunction());
    assertEquals("SELECT DATABASE()", mysql.getCurrentSchemaSql());
    assertEquals("SELECT current_schema()", pg.getCurrentSchemaSql());
    assertEquals("?::bytea", pg.makeBinaryTypeCast());
    assertEquals("?", mysql.makeBinaryTypeCast());
  }

  @Test
  @DisplayName("能力标识与版本特性")
  void capabilities() {
    assertTrue(mysql.supportsUpdateJoin() && mysql.supportsUpdateDeleteLimit() && mysql.supportsUuid());
    assertFalse(mysql.supportsReturning() || mysql.supportsUpdateFrom() || mysql.supportsGroupByAll()
        || mysql.supportsFullJoin() || mysql.supportsSequence() || mysql.supportsMaterializedCTE());
    assertTrue(pg.supportsReturning() && pg.supportsUpdateFrom() && pg.supportsMaterializedCTE()
        && pg.supportsFullJoin() && pg.supportsSequence());
    assertFalse(pg.supportsUpdateJoin() || pg.supportsUpdateDeleteLimit() || pg.supportsGroupByAll());
    assertTrue(Dialects.postgres(19).supportsGroupByAll());
    assertFalse(Dialects.postgres(18).supportsGroupByAll());
    assertFalse(Dialects.postgres(11).supportsMaterializedCTE());
    assertEquals(65535, pg.maxBindParameters());
    assertEquals(8, mysql.getMajorVersion());
    assertEquals("mysql", mysql.getDialectName());
    assertSame(NamingConversion.ofNop(), new PostgreSQLDialect(0, null).namingConversion());
  }

  @Test
  @DisplayName("Upsert 子句")
  void upsert() {
    assertEquals("ON CONFLICT (id) DO UPDATE SET a = EXCLUDED.a",
        pg.makeUpsert(List.of("id", "a"), List.of("id"), List.of("a")));
    assertEquals("ON DUPLICATE KEY UPDATE a = VALUES(a), b = VALUES(b)",
        mysql.makeUpsert(List.of("id", "a", "b"), List.of(), List.of("a", "b")));
  }

  @Test
  @DisplayName("MariaDB：版本能力、锁、序列与 CTE")
  void mariadb() {
    final Dialect m105 = new MariaDBDialect(10, 5, null);
    final Dialect m106 = new MariaDBDialect(10, 6, null);
    assertEquals("mariadb", m105.getDialectName());
    assertEquals("LOCK IN SHARE MODE", m106.makeLockClause(LockMode.FOR_SHARE, null));
    assertEquals("FOR UPDATE NOWAIT", m105.makeLockClause(LockMode.FOR_UPDATE, LockWait.NOWAIT));
    assertEquals("FOR UPDATE SKIP LOCKED", m106.makeLockClause(LockMode.FOR_UPDATE, LockWait.SKIP_LOCKED));
    assertThrows(UnsupportedOperationException.class, () -> m105.makeLockClause(LockMode.FOR_UPDATE, LockWait.SKIP_LOCKED));
    assertThrows(UnsupportedOperationException.class,
        () -> new MariaDBDialect(10, 2, null).makeLockClause(LockMode.FOR_UPDATE, LockWait.NOWAIT));
    assertEquals("SELECT NEXTVAL(`seq_id`)", m105.getSequenceNextValSql("seq_id"));
    assertThrows(IllegalArgumentException.class, () -> m105.getSequenceNextValSql("x); DROP"));
    assertThrows(UnsupportedOperationException.class, () -> new MariaDBDialect(10, 2, null).getSequenceNextValSql("s"));
    assertTrue(new MariaDBDialect(10, 2, null).supportsCte());
    assertFalse(new MariaDBDialect(10, 1, null).supportsCte());
    assertTrue(new MariaDBDialect(11, null).supportsSequence());
    assertTrue(new MariaDBDialect(0, null).supportsCte());
    assertFalse(m106.supportsReturning() || m106.supportsFullJoin());
    assertInstanceOf(MariaDBJsonDialect.class, m106.jsonDialect());
    assertFalse(Dialects.mysql(5).supportsCte());
    assertTrue(Dialects.mysql(0).supportsCte());
  }

  @Test
  @DisplayName("根据连接识别方言")
  void fromConnection() throws SQLException {
    final Dialect maria = Dialect.of(Dialects.metaData("MariaDB", "10.6.12-MariaDB"), null);
    assertInstanceOf(MariaDBDialect.class, maria);
    assertEquals(10, maria.getMajorVersion());
    final Dialect viaMysqlDriver = Dialect.of(Dialects.metaData("MySQL", "5.5.5-10.6.12-MariaDB-1:10.6.12"), null);
    assertInstanceOf(MariaDBDialect.class, viaMysqlDriver);
    assertEquals(10, viaMysqlDriver.getMajorVersion());
    assertEquals("FOR UPDATE SKIP LOCKED", viaMysqlDriver.makeLockClause(LockMode.FOR_UPDATE, LockWait.SKIP_LOCKED));
    assertInstanceOf(MariaDBDialect.class, Dialect.of(Dialects.metaData("MariaDB", "11.4.2"), null));
    assertEquals(MysqlDialect.class, Dialect.of(Dialects.metaData("MySQL", "8.0.36"), null).getClass());
    final Dialect noVersion = Dialect.of(Dialects.metaData("MariaDB", "10.4.<null>"), null);
    assertEquals(10, noVersion.getMajorVersion());
    final Dialect detected = Dialect.fromConnection(Dialects.connection("PostgreSQL", 15));
    assertInstanceOf(PostgreSQLDialect.class, detected);
    assertInstanceOf(SnakeNamingConversion.class, detected.namingConversion());
    assertEquals(15, detected.getMajorVersion());
    assertSame(NamingConversion.ofNop(),
        Dialect.of(Dialects.metaData("MySQL", 8), NamingConversion.ofNop()).namingConversion());
    assertThrows(UnsupportedOperationException.class, () -> Dialect.fromConnection(Dialects.connection("Oracle", 19)));
  }
}
