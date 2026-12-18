// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("UPDATE / DELETE 构建器")
class UpdateDeleteSqlBuilderTest {

  private final Dialect mysql = Dialects.mysql();
  private final Dialect pg = Dialects.postgres();

  @Nested
  @DisplayName("UPDATE SET")
  class UpdateSet {

    @Test
    @DisplayName("赋值、表达式、原始表达式与算术（数值均参数绑定）")
    void set() {
      assertSql(UpdateSqlBuilder.create(mysql, "p")
          .set("name", "a = a + 1").setRaw("price", "price * ?", 2).setRaw("flag", "1").setRaw("cnt", "cnt + ?", 3)
          .setIfNotNull("c", null).setIfNotBlank("d", "").increment("views").decrement("stock", 5)
          .multiply("m", new BigDecimal("1E+10")).divide("dv", 2.5).setNow("updated_at").eq("id", 9),
          "UPDATE p SET name = ?, price = price * ?, flag = 1, cnt = cnt + ?, views = views + ?, stock = stock - ?,"
              + " m = m * ?, dv = dv / ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
          "a = a + 1", 2, 3, 1, 5, new BigDecimal("1E+10"), 2.5, 9);
      assertThrows(IllegalArgumentException.class, () -> UpdateSqlBuilder.create(mysql, "p").setRaw("a", "?"));
      assertThrows(IllegalArgumentException.class, () -> UpdateSqlBuilder.create(mysql, "p").set("a = 1, b", 1));
      assertThrows(NullPointerException.class, () -> UpdateSqlBuilder.create(mysql, "p").increment("a", null));
    }

    @Test
    @DisplayName("子查询与 CASE WHEN 赋值（延迟求值），参数 SET 先于 WHERE")
    void expressionSet() {
      final SelectSqlBuilder cnt = SelectSqlBuilder.create(mysql, "o").columnRaw("COUNT(*)");
      final UpdateSqlBuilder up = UpdateSqlBuilder.create(mysql, "u").setQuery("cnt", cnt)
          .setQuery("lvl", CaseWhen.create().whenRaw("score > ?", 90).then("A").orElse("B")).eq("id", 7);
      cnt.eq("o.s", 1);
      assertSql(up, "UPDATE u SET cnt = (SELECT COUNT(*) FROM o WHERE o.s = ?), lvl = (CASE WHEN score > ? THEN ? ELSE ?"
          + " END) WHERE id = ?", 1, 90, "A", "B", 7);
    }

    @Test
    @DisplayName("Map 赋值与文本拼接")
    void mapAndText() {
      final Map<String, Object> m = new LinkedHashMap<>();
      m.put("a", 1);
      assertSql(UpdateSqlBuilder.create(mysql, "t").setMap(m).appendText("s", "x").prependText("p", "y").eq("id", 1),
          "UPDATE t SET a = ?, s = CONCAT(s, ?), p = CONCAT(?, p) WHERE id = ?", 1, "x", "y", 1);
      assertSql(UpdateSqlBuilder.create(pg, "t").appendText("s", "x").prependText("p", "y").eq("id", 1),
          "UPDATE t SET s = s || ?, p = ? || p WHERE id = ?", "x", "y", 1);
    }
  }

  @Nested
  @DisplayName("安全护栏")
  class Guard {

    @Test
    @DisplayName("无 WHERE 默认拒绝，allowFullTable 放行")
    void fullTable() {
      assertThrows(IllegalStateException.class, () -> UpdateSqlBuilder.create(mysql, "t").set("a", 1).build());
      assertThrows(IllegalStateException.class, () -> DeleteSqlBuilder.create(mysql, "t").build());
      assertSql(UpdateSqlBuilder.create(mysql, "t").set("a", 1).allowFullTable(), "UPDATE t SET a = ?", 1);
      assertSql(DeleteSqlBuilder.create(mysql, "t").allowFullTable(), "DELETE FROM t");
    }

    @Test
    @DisplayName("只有作用域条件仍视为全表操作")
    void scopeOnly() {
      assertThrows(IllegalStateException.class, () -> DeleteSqlBuilder.create(mysql, "t").scopeEq("tenant_id", 1).build());
      assertThrows(IllegalStateException.class,
          () -> UpdateSqlBuilder.create(mysql, "t").scopeEq("tenant_id", 1).set("a", 1).build());
      assertSql(DeleteSqlBuilder.create(mysql, "t").scopeEq("tenant_id", 1).eq("id", 2),
          "DELETE FROM t WHERE tenant_id = ? AND id = ?", 1, 2);
    }

    @Test
    @DisplayName("空集合 IN 不会变成全表操作")
    void emptyIn() {
      assertSql(DeleteSqlBuilder.create(mysql, "logs").in("id", List.of()), "DELETE FROM logs WHERE 1 = 0");
      assertSql(UpdateSqlBuilder.create(mysql, "u").set("a", 1).in("id", List.of()), "UPDATE u SET a = ? WHERE 1 = 0", 1);
    }

    @Test
    @DisplayName("UPDATE 必须有 SET；toString 不抛异常")
    void requireSet() {
      assertThrows(IllegalStateException.class, () -> UpdateSqlBuilder.create(mysql, "t").eq("id", 1).build());
      assertEquals("UPDATE t SET a = ? WHERE id = ?", UpdateSqlBuilder.create(mysql, "t").set("a", 1).eq("id", 1).toString());
      assertTrue(DeleteSqlBuilder.create(mysql, "t").toString().contains("invalid"));
    }
  }

  @Nested
  @DisplayName("多表更新")
  class MultiTable {

    @Test
    @DisplayName("MySQL JOIN 更新")
    void mysqlJoin() {
      assertSql(UpdateSqlBuilder.create(mysql, "orders", "o").innerJoin("users", "u", "o.uid", "u.id")
          .set("o.status", "vip").eq("u.level", "VIP"),
          "UPDATE orders AS o JOIN users AS u ON o.uid = u.id SET o.status = ? WHERE u.level = ?", "vip", "VIP");
      assertThrows(UnsupportedOperationException.class,
          () -> UpdateSqlBuilder.create(mysql, "o").from("u").set("a", 1).eq("x", 1).build());
    }

    @Test
    @DisplayName("PostgreSQL FROM 更新，FROM 参数位于 SET 之后")
    void pgFrom() {
      final SelectSqlBuilder sub = SelectSqlBuilder.create(pg, "users").column("id").eq("level", "VIP");
      assertSql(UpdateSqlBuilder.create(pg, "orders", "o").set("status", "vip").from(sub, "u")
          .whereRaw("o.uid = u.id").eq("o.status", "pending"),
          "UPDATE orders AS o SET status = ? FROM (SELECT id FROM users WHERE level = ?) AS u"
              + " WHERE (o.uid = u.id) AND o.status = ?",
          "vip", "VIP", "pending");
      assertThrows(UnsupportedOperationException.class,
          () -> UpdateSqlBuilder.create(pg, "o").innerJoin("u", null, "u.id", "o.uid").set("a", 1).eq("x", 1).build());
    }
  }

  @Nested
  @DisplayName("RETURNING / LIMIT / WITH")
  class Extras {

    @Test
    @DisplayName("PostgreSQL RETURNING")
    void returning() {
      assertSql(UpdateSqlBuilder.create(pg, "t").set("a", 1).eq("id", 2).returning("id", "a"),
          "UPDATE t SET a = ? WHERE id = ? RETURNING id, a", 1, 2);
      assertSql(DeleteSqlBuilder.create(pg, "t", "x").eq("x.id", 2).returning("*"),
          "DELETE FROM t AS x WHERE x.id = ? RETURNING *", 2);
      assertThrows(UnsupportedOperationException.class, () -> DeleteSqlBuilder.create(mysql, "t").returning("id"));
      assertThrows(UnsupportedOperationException.class, () -> UpdateSqlBuilder.create(mysql, "t").returning("id"));
    }

    @Test
    @DisplayName("MySQL LIMIT")
    void limit() {
      assertSql(DeleteSqlBuilder.create(mysql, "logs").lt("ts", 100).limit(1000),
          "DELETE FROM logs WHERE ts < ? LIMIT 1000", 100);
      assertSql(UpdateSqlBuilder.create(mysql, "q").set("s", 1).eq("s", 0).limit(10),
          "UPDATE q SET s = ? WHERE s = ? LIMIT 10", 1, 0);
      assertThrows(UnsupportedOperationException.class, () -> DeleteSqlBuilder.create(pg, "t").limit(1));
      assertThrows(UnsupportedOperationException.class, () -> UpdateSqlBuilder.create(pg, "t").limit(1));
      assertThrows(IllegalArgumentException.class, () -> DeleteSqlBuilder.create(mysql, "t").limit(0));
    }

    @Test
    @DisplayName("DELETE 使用 CTE 与子查询条件")
    void deleteWithCte() {
      final SelectSqlBuilder stale = SelectSqlBuilder.create(pg, "sessions").column("id").lt("ts", 5);
      assertSql(DeleteSqlBuilder.create(pg, "sessions").with("stale", stale)
          .in("id", SelectSqlBuilder.create(pg, "stale").column("id")),
          "WITH stale AS (\nSELECT id FROM sessions WHERE ts < ?\n)\nDELETE FROM sessions WHERE id IN (SELECT id FROM stale)",
          5);
      assertSql(UpdateSqlBuilder.create(pg, "t").with("x", stale).set("a", 1).eq("id", 1),
          "WITH x AS (\nSELECT id FROM sessions WHERE ts < ?\n)\nUPDATE t SET a = ? WHERE id = ?", 5, 1, 1);
    }
  }
}
