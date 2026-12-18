// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.json;

import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.JsonType;
import cn.dinodev.sql.builder.JsonOperations;
import cn.dinodev.sql.builder.UpdateSqlBuilder;
import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.dialect.JsonDialect;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("JSON 操作")
class JsonTest {

  private final Dialect mysql = Dialects.mysql();
  private final Dialect pg = Dialects.postgres();

  @Nested
  @DisplayName("JsonPath")
  class Path {

    @Test
    @DisplayName("构造方式与不可变视图")
    void build() {
      assertEquals(List.of("a", "b", 0), JsonPath.of("a.b").index(0).getSegments());
      assertEquals(List.of("x", 1), JsonPath.of("x", 1).getSegments());
      assertTrue(JsonPath.of("").isEmpty());
      final JsonPath p = JsonPath.of("a");
      assertEquals(2, p.copy().key("b").size());
      assertEquals(1, p.size());
      assertThrows(UnsupportedOperationException.class, () -> p.getSegments().add("x"));
      assertThrows(IllegalArgumentException.class, () -> JsonPath.of().key(""));
      assertThrows(IllegalArgumentException.class, () -> JsonPath.of().index(-1));
      assertThrows(IllegalArgumentException.class, () -> JsonPath.of("a", 1.5));
    }

    @Test
    @DisplayName("格式化：特殊键名与 null 关键字被引用")
    void format() {
      final JsonDialect my = mysql.jsonDialect();
      final JsonDialect pj = pg.jsonDialect();
      final JsonPath path = JsonPath.of().key("a").key("b.c").key("q\"'x").index(2);
      assertEquals("$.a.\"b.c\".\"q\\\"'x\"[2]", my.formatPath(path));
      assertEquals("{a,\"b.c\",\"q\\\"'x\",2}", pj.formatPath(path));
      assertEquals("$", my.formatPath(JsonPath.of()));
      assertEquals("{\"null\",\"NULL\",nullable}", pj.formatPath(JsonPath.of("null", "NULL", "nullable")));
    }
  }

  @Nested
  @DisplayName("PostgreSQL JSONB")
  class Postgres {

    @Test
    @DisplayName("路径以参数绑定")
    void pathsAreBound() {
      assertSql(UpdateSqlBuilder.create(pg, "t").jsonb("data", ops -> ops.setPath(JsonPath.of("a'; DROP TABLE t; --"), "1"))
          .eq("id", 1),
          "UPDATE t SET data = jsonb_set(data, ?::text[], ?::jsonb, true) WHERE id = ?",
          "{\"a'; DROP TABLE t; --\"}", "1", 1);
    }

    @Test
    @DisplayName("链式操作：嵌套加括号，参数与占位符顺序一致")
    void chained() {
      assertSql(UpdateSqlBuilder.create(pg, "t")
          .jsonb("data", ops -> ops.merge("{\"a\":1}").removeKey("b").prependArray("[0]").removeKey("c", "d")
              .removePath(JsonPath.of("e", 0)).setPath(JsonPath.of("f"), "2", false).stripNulls())
          .eq("id", 1),
          "UPDATE t SET data = jsonb_strip_nulls(jsonb_set((((?::jsonb || ((data || ?::jsonb) - ?::text))"
              + " - ?::text[]) #- ?::text[]), ?::text[], ?::jsonb, false)) WHERE id = ?",
          "[0]", "{\"a\":1}", "b", "{c,d}", "{e,0}", "{f}", "2", 1);
    }

    @Test
    @DisplayName("set 整体替换并丢弃之前的操作；数组元素操作")
    void setAndArrays() {
      assertSql(UpdateSqlBuilder.create(pg, "t").jsonb("data", ops -> ops.merge("{}").set("{\"x\":1}")).eq("id", 1),
          "UPDATE t SET data = ?::jsonb WHERE id = ?", "{\"x\":1}", 1);
      assertSql(UpdateSqlBuilder.create(pg, "t").jsonb("data", ops -> ops.set("[]").appendArray("1")).eq("id", 1),
          "UPDATE t SET data = ?::jsonb || ?::jsonb WHERE id = ?", "[]", "1", 1);
      assertSql(UpdateSqlBuilder.create(pg, "t")
          .jsonb("tags", ops -> ops.appendArray("\"x\"").setArrayElement(0, "\"y\"").removeArrayElement(1)).eq("id", 1),
          "UPDATE t SET tags = jsonb_set((tags || ?::jsonb), ?::text[], ?::jsonb, true) #- ?::text[] WHERE id = ?",
          "\"x\"", "{0}", "\"y\"", "{1}", 1);
    }

    @Test
    @DisplayName("JSON 类型仅支持 strip nulls")
    void jsonTypeLimits() {
      assertThrows(UnsupportedOperationException.class,
          () -> UpdateSqlBuilder.create(pg, "t").json("d", ops -> ops.merge("{}")));
      assertSql(UpdateSqlBuilder.create(pg, "t").json("d", JsonOperations::stripNulls).setJson("e", "{}").eq("id", 1),
          "UPDATE t SET d = json_strip_nulls(d), e = ?::json WHERE id = ?", "{}", 1);
      final JsonDialect pj = pg.jsonDialect();
      assertThrows(UnsupportedOperationException.class, () -> pj.jsonSetPath(JsonType.JSON, "c", JsonPath.of("a"), 1, true));
      assertThrows(UnsupportedOperationException.class, () -> pj.jsonRemovePath(JsonType.JSON, "c", JsonPath.of("a")));
      assertThrows(UnsupportedOperationException.class, () -> pj.jsonArrayAppend(JsonType.JSON, "c", 1));
      assertThrows(UnsupportedOperationException.class, () -> pj.jsonArrayPrepend(JsonType.JSON, "c", 1));
      assertThrows(UnsupportedOperationException.class, () -> pj.jsonRemoveKeys(JsonType.JSON, "c", "a"));
      assertThrows(IllegalArgumentException.class, () -> pj.jsonRemoveKeys(JsonType.JSONB, "c"));
    }
  }

  @Nested
  @DisplayName("MySQL JSON")
  class Mysql {

    @Test
    @DisplayName("函数嵌套不额外加括号，写入值按 JSON 解析")
    void chained() {
      assertSql(UpdateSqlBuilder.create(mysql, "t")
          .json("data", ops -> ops.merge("{}").setPath(JsonPath.of("a.b"), "1").setPath(JsonPath.of("c"), "2", false)
              .removeKey("x", "y").removePath(JsonPath.of("z", 0)).appendArray("3").prependArray("4"))
          .eq("id", 1),
          "UPDATE t SET data = JSON_ARRAY_INSERT(JSON_ARRAY_APPEND(JSON_REMOVE(JSON_REMOVE(JSON_REPLACE(JSON_SET("
              + "JSON_MERGE_PATCH(data, ?), ?, CAST(? AS JSON)), ?, CAST(? AS JSON)), ?, ?), ?), '$',"
              + " CAST(? AS JSON)), '$[0]', CAST(? AS JSON)) WHERE id = ?",
          "{}", "$.a.b", "1", "$.c", "2", "$.x", "$.y", "$.z[0]", "3", "4", 1);
    }

    @Test
    @DisplayName("MariaDB 写入值使用 JSON_EXTRACT(?, '$')")
    void mariadb() {
      assertSql(UpdateSqlBuilder.create(new cn.dinodev.sql.dialect.MariaDBDialect(10, 6, null), "t")
          .json("d", ops -> ops.setPath(JsonPath.of("a"), "1").appendArray("2")).eq("id", 1),
          "UPDATE t SET d = JSON_ARRAY_APPEND(JSON_SET(d, ?, JSON_EXTRACT(?, '$')), '$', JSON_EXTRACT(?, '$'))"
              + " WHERE id = ?",
          "$.a", "1", "2", 1);
    }

    @Test
    @DisplayName("空操作不产生赋值；应用后继续使用抛异常；不支持 strip nulls")
    void lifecycle() {
      assertSql(UpdateSqlBuilder.create(mysql, "t").json("d", ops -> { }).set("a", 1).eq("id", 1),
          "UPDATE t SET a = ? WHERE id = ?", 1, 1);
      final List<JsonOperations> leaked = new ArrayList<>();
      UpdateSqlBuilder.create(mysql, "t").json("d", leaked::add);
      assertThrows(IllegalStateException.class, () -> leaked.get(0).merge("{}"));
      assertThrows(IllegalStateException.class, () -> leaked.get(0).set("{}"));
      assertThrows(UnsupportedOperationException.class,
          () -> UpdateSqlBuilder.create(mysql, "t").json("d", JsonOperations::stripNulls));
      assertThrows(IllegalArgumentException.class,
          () -> mysql.jsonDialect().jsonRemoveKeys(JsonType.JSON, "c", new String[] { null }));
      assertEquals("mysql", mysql.jsonDialect().getDialectName());
      assertEquals("postgresql", pg.jsonDialect().getDialectName());
    }
  }
}
