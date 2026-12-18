// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("INSERT 构建器")
class InsertSqlBuilderTest {

  private final Dialect mysql = Dialects.mysql();
  private final Dialect pg = Dialects.postgres();

  @Nested
  @DisplayName("逐列赋值")
  class SetMode {

    @Test
    @DisplayName("值、表达式与可选赋值")
    void set() {
      assertSql(InsertSqlBuilder.create(mysql, "users")
          .set("name", "张三").setRaw("status", "UPPER(?)", "active").setRaw("created_at", "NOW()")
          .setIfNotNull("nick", null).setIfNotBlank("email", " ").setIfNotBlank("phone", "138").set("memo", null)
          .setNull("deleted_at").setDefault("level").setNow("updated_at").setGenUuid("uid"),
          "INSERT INTO users (name, status, created_at, phone, memo, deleted_at, level, updated_at, uid)"
              + " VALUES (?, UPPER(?), NOW(), ?, ?, NULL, DEFAULT, CURRENT_TIMESTAMP, UUID())",
          "张三", "active", "138", null);
    }

    @Test
    @DisplayName("Map 赋值；同一列重复赋值抛异常")
    void map() {
      final Map<String, Object> m = new LinkedHashMap<>();
      m.put("a", 1);
      m.put("b", null);
      assertSql(InsertSqlBuilder.create(mysql, "t").setMapIfNotNull(m), "INSERT INTO t (a) VALUES (?)", 1);
      assertSql(InsertSqlBuilder.create(mysql, "t").setMap(m), "INSERT INTO t (a, b) VALUES (?, ?)", 1, null);
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(mysql, "t").set("a", 1).set("a", 2));
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(mysql, "t").set("`a`", 1).set("A", 2));
      final InsertSqlBuilder ins = InsertSqlBuilder.create(mysql, "t").set("a", 1).set("`b`", 2);
      assertEquals(List.of("a", "`b`"), ins.assignedColumns());
      assertFalse(ins.updatesOnConflict());
      assertTrue(ins.onConflictDoUpdate(List.of("a")).updatesOnConflict());
      assertFalse(InsertSqlBuilder.create(pg, "t").set("a", 1).onConflictDoNothing("a").updatesOnConflict());
    }

    @Test
    @DisplayName("PostgreSQL 类型化值与表达式赋值")
    void pgTypedValues() {
      final byte[] bytes = { 1 };
      assertSql(InsertSqlBuilder.create(pg, "t").setJsonb("j", "{}").setJson("k", "[]")
          .setArray("tags", new int[] { 1, 2 }).setArray("names", List.of("x")).setBytea("b", bytes).setGenUuid("id")
          .setQuery("lvl", CaseWhen.create().whenRaw("? > 1", 5).then("hi")),
          "INSERT INTO t (j, k, tags, names, b, id, lvl) VALUES (?::jsonb, ?::json, ARRAY[?, ?], ARRAY[?], ?::bytea,"
              + " gen_random_uuid(), (CASE WHEN ? > 1 THEN ? END))",
          "{}", "[]", 1, 2, "x", bytes, 5, "hi");
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(pg, "t").setArray("a", 1));
      assertSql(InsertSqlBuilder.create(pg, "t").setArray("a", List.of()), "INSERT INTO t (a) VALUES ('{}')");
      assertThrows(UnsupportedOperationException.class,
          () -> InsertSqlBuilder.create(mysql, "t").setArray("a", List.of(1)));
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(pg, "t").setRaw("a", "f(?)"));
    }
  }

  @Nested
  @DisplayName("批量与 INSERT SELECT")
  class Batch {

    @Test
    @DisplayName("多行 VALUES，具体数组类型的集合按多行处理")
    void multiRow() {
      assertSql(InsertSqlBuilder.create(mysql, "users").columns("name", "age").values("张三", 25)
          .values(List.<Object[]>of(new Object[] { "李四", 30 })),
          "INSERT INTO users (name, age) VALUES (?, ?), (?, ?)", "张三", 25, "李四", 30);
      final List<String[]> rows = List.of(new String[] { "a" }, new String[] { "b" });
      assertSql(InsertSqlBuilder.create(mysql, "t").columns("name").values(rows),
          "INSERT INTO t (name) VALUES (?), (?)", "a", "b");
    }

    @Test
    @DisplayName("INSERT ... SELECT（延迟求值）")
    void insertSelect() {
      final SelectSqlBuilder q = SelectSqlBuilder.create(mysql, "src").columns("a", "b");
      final InsertSqlBuilder insert = InsertSqlBuilder.create(mysql, "dst").columns("a", "b").select(q);
      q.eq("s", 1);
      assertSql(insert, "INSERT INTO dst (a, b) SELECT a, b FROM src WHERE s = ?", 1);
    }

    @Test
    @DisplayName("非法组合")
    void invalid() {
      assertThrows(IllegalStateException.class, () -> InsertSqlBuilder.create(mysql, "t").build());
      assertThrows(IllegalStateException.class, () -> InsertSqlBuilder.create(mysql, "t").values(1));
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(mysql, "t").columns("a").values(1, 2));
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(mysql, "t").columns());
      assertThrows(IllegalStateException.class,
          () -> InsertSqlBuilder.create(mysql, "t").set("a", 1).columns("b").values(2).build());
      assertThrows(IllegalStateException.class, () -> InsertSqlBuilder.create(mysql, "t").columns("a").build());
      assertThrows(IllegalStateException.class, () -> InsertSqlBuilder.create(mysql, "t").columns("a").values(1)
          .select(SelectSqlBuilder.create(mysql, "s")).build());
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(mysql, " "));
      assertTrue(InsertSqlBuilder.create(mysql, "t").toString().contains("invalid"));
    }
  }

  @Nested
  @DisplayName("Upsert 与 RETURNING")
  class Upsert {

    @Test
    @DisplayName("PostgreSQL ON CONFLICT DO UPDATE / DO NOTHING")
    void pg() {
      assertSql(InsertSqlBuilder.create(pg, "u").set("id", 1).set("name", "a").set("age", 2)
          .onConflictDoUpdate(List.of("id")).returning("id"),
          "INSERT INTO u (id, name, age) VALUES (?, ?, ?) ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name,"
              + " age = EXCLUDED.age RETURNING id",
          1, "a", 2);
      assertSql(InsertSqlBuilder.create(pg, "u").columns("id", "name").values(1, "a")
          .onConflictDoUpdate(List.of("id"), "name"),
          "INSERT INTO u (id, name) VALUES (?, ?) ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name", 1, "a");
      assertSql(InsertSqlBuilder.create(pg, "u").set("id", 1).onConflictDoNothing("id"),
          "INSERT INTO u (id) VALUES (?) ON CONFLICT (id) DO NOTHING", 1);
      assertSql(InsertSqlBuilder.create(pg, "u").set("id", 1).onConflictDoNothing(),
          "INSERT INTO u (id) VALUES (?) ON CONFLICT DO NOTHING", 1);
      assertThrows(IllegalArgumentException.class,
          () -> InsertSqlBuilder.create(pg, "u").set("id", 1).onConflictDoUpdate(List.of(), "id").build());
    }

    @Test
    @DisplayName("MySQL ON DUPLICATE KEY UPDATE，不支持 RETURNING")
    void mysql() {
      assertSql(InsertSqlBuilder.create(mysql, "u").set("id", 1).set("name", "a").onConflictDoUpdate(List.of("id")),
          "INSERT INTO u (id, name) VALUES (?, ?) ON DUPLICATE KEY UPDATE name = VALUES(name)", 1, "a");
      assertSql(InsertSqlBuilder.create(mysql, "u").set("id", 1).set("name", "a").onConflictDoNothing("id"),
          "INSERT INTO u (id, name) VALUES (?, ?) ON DUPLICATE KEY UPDATE id = id", 1, "a");
      assertThrows(UnsupportedOperationException.class, () -> InsertSqlBuilder.create(mysql, "u").returning("id"));
      assertThrows(IllegalArgumentException.class, () -> InsertSqlBuilder.create(pg, "u").returning());
    }

    @Test
    @DisplayName("WITH 子句")
    void withCte() {
      assertSql(InsertSqlBuilder.create(pg, "dst").with("src", SelectSqlBuilder.create(pg, "x").eq("a", 1))
          .columns("a").select(SelectSqlBuilder.create(pg, "src").column("a")),
          "WITH src AS (\nSELECT * FROM x WHERE a = ?\n)\nINSERT INTO dst (a) SELECT a FROM src", 1);
    }

    @Test
    @DisplayName("MySQL 的 WITH 位于 INSERT 列之后，VALUES 模式不支持")
    void mysqlWith() {
      assertSql(InsertSqlBuilder.create(mysql, "dst").with("src", SelectSqlBuilder.create(mysql, "x").eq("a", 1))
          .columns("a").select(SelectSqlBuilder.create(mysql, "src").column("a")),
          "INSERT INTO dst (a) WITH src AS (\nSELECT * FROM x WHERE a = ?\n)\nSELECT a FROM src", 1);
      assertThrows(UnsupportedOperationException.class, () -> InsertSqlBuilder.create(mysql, "dst")
          .with("src", SelectSqlBuilder.create(mysql, "x")).set("a", 1).build());
    }
  }
}
