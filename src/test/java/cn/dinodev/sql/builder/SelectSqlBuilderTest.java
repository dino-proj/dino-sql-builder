// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.builder;

import static cn.dinodev.sql.testutil.SqlAssert.assertFragment;
import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.LockMode;
import cn.dinodev.sql.LockWait;
import cn.dinodev.sql.MaterializationHint;
import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.Oper;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("SELECT 构建器")
class SelectSqlBuilderTest {

  private final Dialect mysql = Dialects.mysql();
  private final Dialect pg = Dialects.postgres();

  private SelectSqlBuilder select(String table) {
    return SelectSqlBuilder.create(mysql, table);
  }

  @Nested
  @DisplayName("列与 FROM")
  class ColumnsAndFrom {

    @Test
    @DisplayName("默认 *，列、别名、DISTINCT")
    void columns() {
      assertSql(select("t"), "SELECT * FROM t");
      assertSql(select("t").distinct().columns("a", "b").column("c").column("d", "dd"),
          "SELECT DISTINCT a, b, c, d AS dd FROM t");
      assertThrows(IllegalArgumentException.class, () -> select("t").column(" "));
    }

    @Test
    @DisplayName("标识符校验：列/表/别名拒绝表达式，xxxRaw 原样拼接")
    void identifierValidation() {
      assertSql(SelectSqlBuilder.create(pg, "t").columns("*", "t.*", "t.id", "\"order\"").column("a", "\"x y\""),
          "SELECT *, t.*, t.id, \"order\", a AS \"x y\" FROM t");
      assertSql(SelectSqlBuilder.create(mysql, "t").column("`order`").columnRaw("COUNT(*) + ?", 1)
          .columnRawAs("MAX(a)", "m"), "SELECT `order`, COUNT(*) + ?, MAX(a) AS m FROM t", 1);
      assertThrows(IllegalArgumentException.class, () -> select("t").column("count(1)"));
      assertThrows(IllegalArgumentException.class, () -> select("t").column("a", "b c"));
      assertThrows(IllegalArgumentException.class, () -> select("t").column("a", "t.b"));
      assertThrows(IllegalArgumentException.class, () -> select("t; drop table t"));
      assertThrows(IllegalArgumentException.class, () -> select("t").eq("a = 1 OR 1", 1));
      assertThrows(IllegalArgumentException.class, () -> select("t").in("(a)", List.of(1, 2)));
      assertThrows(IllegalArgumentException.class, () -> select("t").groupBy("DATE(a)"));
      assertSql(select("t").groupByRaw("DATE(a)"), "SELECT * FROM t GROUP BY DATE(a)");
      assertThrows(IllegalArgumentException.class, () -> select("t").scopeEq("a OR 1=1", 1));
      assertThrows(IllegalArgumentException.class, () -> select("t").eq("\"a\"", 1));
      assertThrows(IllegalArgumentException.class, () -> WindowSpec.over().partitionBy("a + 1"));
      assertThrows(IllegalArgumentException.class, () -> CaseWhen.create().whenRaw("1 = 1").thenColumn("a b"));
    }

    @Test
    @DisplayName("表别名、多表、子查询 FROM")
    void from() {
      assertSql(SelectSqlBuilder.create(mysql, "users", "u").from("roles", "r"), "SELECT * FROM users AS u, roles AS r");
      final SelectSqlBuilder sub = select("orders").column("uid").eq("s", 1);
      assertSql(SelectSqlBuilder.create(sub, "o").eq("o.uid", 2),
          "SELECT * FROM (SELECT uid FROM orders WHERE s = ?) AS o WHERE o.uid = ?", 1, 2);
      assertSql(SelectSqlBuilder.create(mysql).columnRaw("1"), "SELECT 1");
      assertThrows(IllegalArgumentException.class, () -> select(" "));
      assertThrows(NullPointerException.class, () -> SelectSqlBuilder.create((Dialect) null, "t"));
    }
  }

  @Nested
  @DisplayName("JOIN")
  class Join {

    @Test
    @DisplayName("各类 JOIN")
    void joins() {
      assertSql(SelectSqlBuilder.create(pg, "a").innerJoin("b", null, "a.id", "b.a_id").leftJoin("c", "cc", "cc.id", "a.c_id")
          .rightJoin("d", null, "d.id", "a.d_id").rightJoin("e", "ee", "ee.id", "a.e_id").fullJoin("f", null, "f.id", "a.f_id")
          .crossJoin("g", null).innerJoinUsing("h", "id", "k").leftJoinUsing("i", "id").naturalJoin("j")
          .innerJoin("k", "kk", "kk.id", "a.k_id").leftJoin("l", null, "l.id", "a.l_id"),
          "SELECT * FROM a JOIN b ON a.id = b.a_id LEFT JOIN c AS cc ON cc.id = a.c_id RIGHT JOIN d ON d.id = a.d_id"
              + " RIGHT JOIN e AS ee ON ee.id = a.e_id FULL JOIN f ON f.id = a.f_id CROSS JOIN g"
              + " JOIN h USING (id, k) LEFT JOIN i USING (id) NATURAL JOIN j JOIN k AS kk ON kk.id = a.k_id"
              + " LEFT JOIN l ON l.id = a.l_id");
    }

    @Test
    @DisplayName("ON 条件参数绑定，参数位于 WHERE 之前")
    void joinParams() {
      final SelectSqlBuilder sub = select("o").column("uid").eq("s", 1);
      assertSql(select("u").leftJoinRaw("orders", "o", "o.uid = u.id AND o.status = ?", "paid")
          .innerJoinRaw(sub, "x", "x.uid = u.id AND x.k > ?", 5).rightJoin("r", "rr", "rr.id", "u.id").eq("u.a", 2),
          "SELECT * FROM u LEFT JOIN orders AS o ON o.uid = u.id AND o.status = ?"
              + " JOIN (SELECT uid FROM o WHERE s = ?) AS x ON x.uid = u.id AND x.k > ? RIGHT JOIN r AS rr ON rr.id = u.id"
              + " WHERE u.a = ?",
          "paid", 1, 5, 2);
      assertThrows(IllegalArgumentException.class, () -> select("u").leftJoinRaw("o", "o", "o.s = ?"));
      assertThrows(IllegalArgumentException.class, () -> select("u").leftJoin("o", "o", "o.s = 1", "u.id"));
      assertThrows(IllegalArgumentException.class, () -> select("u").leftJoin("o; DROP", null, "o.id", "u.id"));
    }

    @Test
    @DisplayName("子查询 JOIN，MySQL 不支持 FULL JOIN")
    void subQueryJoin() {
      final SelectSqlBuilder sub = select("o").column("uid").columnRawAs("COUNT(*)", "n").eq("s", 1).groupBy("uid");
      assertSql(select("u").innerJoin(sub, "x", "x.uid", "u.id").leftJoin(sub, "y", "y.uid", "u.id").eq("u.k", 2),
          "SELECT * FROM u JOIN (SELECT uid, COUNT(*) AS n FROM o WHERE s = ? GROUP BY uid) AS x ON x.uid = u.id"
              + " LEFT JOIN (SELECT uid, COUNT(*) AS n FROM o WHERE s = ? GROUP BY uid) AS y ON y.uid = u.id"
              + " WHERE u.k = ?",
          1, 1, 2);
      assertThrows(UnsupportedOperationException.class, () -> select("a").fullJoin("b", null, "b.id", "a.id"));
    }
  }

  @Nested
  @DisplayName("GROUP BY / HAVING")
  class GroupHaving {

    @Test
    @DisplayName("HAVING 参数位于 WHERE 之后；OR 只在 havingAnyOf 分组内")
    void having() {
      assertSql(select("o").columns("uid").eq("s", 1).groupBy("uid").havingCount(Oper.GT, 5)
          .havingAnyOf(h -> h.sum("a", Oper.GTE, 100).raw("MAX(a) > ? OR MIN(a) < ?", 9, 1)
              .allOf(k -> k.avg("a", Oper.LT, 3).min("a", Oper.GT, 0)))
          .havingMax("a", Oper.LTE, 50).havingAllOf(h -> h.count("uid", Oper.GT, 1).column("uid", Oper.NE, 7)),
          "SELECT uid FROM o WHERE s = ? GROUP BY uid HAVING COUNT(*) > ?"
              + " AND (SUM(a) >= ? OR (MAX(a) > ? OR MIN(a) < ?) OR (AVG(a) < ? AND MIN(a) > ?))"
              + " AND MAX(a) <= ? AND (COUNT(uid) > ? AND uid <> ?)",
          1, 5L, 100, 9, 1, 3, 0, 50, 1L, 7);
      assertSql(select("o").groupBy("a").havingAnyOf(h -> h.max("b", Oper.GT, 1).anyOf(k -> k.count(Oper.EQ, 0))),
          "SELECT * FROM o GROUP BY a HAVING (MAX(b) > ? OR COUNT(*) = ?)", 1, 0L);
      assertThrows(IllegalArgumentException.class, () -> select("o").havingAnyOf(h -> h.sum("a + b", Oper.GT, 1)));
      assertSql(select("o").groupBy("a").havingRaw("COUNT(*) > 1"), "SELECT * FROM o GROUP BY a HAVING COUNT(*) > 1");
      assertThrows(IllegalArgumentException.class, () -> select("o").havingRaw("SUM(a) > ?"));
    }

    @Test
    @DisplayName("GROUP BY ALL 仅 PostgreSQL 19+")
    void groupByAll() {
      assertSql(SelectSqlBuilder.create(Dialects.postgres(19), "s").column("r").columnRaw("SUM(x)").groupByAll(),
          "SELECT r, SUM(x) FROM s GROUP BY ALL");
      assertThrows(UnsupportedOperationException.class, () -> SelectSqlBuilder.create(pg, "s").groupByAll());
    }
  }

  @Nested
  @DisplayName("ORDER BY / LIMIT")
  class OrderLimit {

    @Test
    @DisplayName("排序方式")
    void orderBy() {
      assertSql(SelectSqlBuilder.create(pg, "t").orderBy("a", true).orderByDesc("b", "c").orderByAsc("d")
          .orderByPosition(2, false).orderByCollate("f", true, "C").orderBy("g", false, NullsOrder.NULLS_LAST)
          .orderBy("h", true, null).orderByRaw("COUNT(*) DESC"),
          "SELECT * FROM t ORDER BY a ASC, b DESC, c DESC, d ASC, 2 DESC, f COLLATE C ASC, g DESC NULLS LAST,"
              + " h ASC, COUNT(*) DESC");
      assertThrows(IllegalArgumentException.class, () -> select("t").orderByPosition(0, true));
    }

    @Test
    @DisplayName("按列名排序的方法都校验标识符，阻止注入")
    void identifierValidation() {
      assertSql(select("t").orderBy("t.create_at", false), "SELECT * FROM t ORDER BY t.create_at DESC");
      assertThrows(IllegalArgumentException.class, () -> select("t").orderBy("id; DROP TABLE t", true));
      assertThrows(IllegalArgumentException.class, () -> select("t").orderByDesc("(SELECT 1)"));
      assertThrows(IllegalArgumentException.class, () -> select("t").orderBy("id DESC", true, NullsOrder.NULLS_LAST));
      assertThrows(IllegalArgumentException.class, () -> select("t").orderByCollate("a", true, "x; --"));
      assertSql(SelectSqlBuilder.create(pg, "t").orderBy("\"order\"", true).orderBy("t.\"desc\"", false),
          "SELECT * FROM t ORDER BY \"order\" ASC, t.\"desc\" DESC");
      assertSql(select("t").orderBy("`order`", true), "SELECT * FROM t ORDER BY `order` ASC");
      assertThrows(IllegalArgumentException.class, () -> select("t").orderBy("\"a\" DESC, \"b\"", true));
      assertThrows(IllegalArgumentException.class, () -> select("t").orderBy("`a` DESC", true));
      assertThrows(IllegalArgumentException.class, () -> select("t").orderBy("\"order\"", true));
      assertThrows(IllegalArgumentException.class, () -> SelectSqlBuilder.create(pg, "t").orderBy("`order`", true));
    }

    @Test
    @DisplayName("MySQL 以 IS NULL 排序模拟 NULLS FIRST / LAST")
    void mysqlNullsOrder() {
      assertSql(select("t").orderBy("a", true, NullsOrder.NULLS_FIRST).orderBy("b", false, NullsOrder.NULLS_LAST),
          "SELECT * FROM t ORDER BY a IS NULL DESC, a ASC, b IS NULL ASC, b DESC");
    }

    @Test
    @DisplayName("分页与只有 OFFSET")
    void limit() {
      assertSql(select("t").limit(10), "SELECT * FROM t LIMIT 10");
      assertSql(select("t").page(3, 20), "SELECT * FROM t LIMIT 20 OFFSET 40");
      assertSql(select("t").limit(5, 10), "SELECT * FROM t LIMIT 5 OFFSET 10");
      assertSql(SelectSqlBuilder.create(pg, "t").offset(5), "SELECT * FROM t OFFSET 5");
      assertSql(select("t").offset(5), "SELECT * FROM t LIMIT 18446744073709551615 OFFSET 5");
      assertThrows(IllegalArgumentException.class, () -> select("t").limit(0));
      assertThrows(IllegalArgumentException.class, () -> select("t").offset(-1));
      assertThrows(IllegalArgumentException.class, () -> select("t").page(0, 10));
    }
  }

  @Nested
  @DisplayName("UNION / WITH")
  class UnionWith {

    @Test
    @DisplayName("UNION / UNION ALL；成员带 ORDER BY / LIMIT 时加括号")
    void union() {
      final SelectSqlBuilder q2 = select("b").column("n").eq("y", 2);
      final SelectSqlBuilder q3 = select("c").column("n").orderByDesc("n").limit(1);
      assertSql(select("a").column("n").eq("x", 1).union(q2).unionAll(q3).orderByAsc("n"),
          "SELECT n FROM a WHERE x = ?\nUNION\nSELECT n FROM b WHERE y = ?\nUNION ALL\n"
              + "(SELECT n FROM c ORDER BY n DESC LIMIT 1) ORDER BY n ASC",
          1, 2);
    }

    @Test
    @DisplayName("CTE、递归 CTE 与物化提示")
    void with() {
      final SelectSqlBuilder cte = select("orders").columns("uid").eq("s", 1);
      assertSql(select("x").with("x", cte).gt("n", 2),
          "WITH x AS (\nSELECT uid FROM orders WHERE s = ?\n)\nSELECT * FROM x WHERE n > ?", 1, 2);
      assertSql(SelectSqlBuilder.create(pg, "x").withRecursive("x", cte).with("y", cte, MaterializationHint.NOT_MATERIALIZED),
          "WITH RECURSIVE x AS (\nSELECT uid FROM orders WHERE s = ?\n),\n"
              + "y AS NOT MATERIALIZED (\nSELECT uid FROM orders WHERE s = ?\n)\nSELECT * FROM x",
          1, 1);
      assertThrows(UnsupportedOperationException.class,
          () -> select("x").with("x", cte, MaterializationHint.MATERIALIZED));
      assertThrows(UnsupportedOperationException.class,
          () -> SelectSqlBuilder.create(Dialects.mysql(5), "x").with("x", cte));
      assertThrows(UnsupportedOperationException.class,
          () -> SelectSqlBuilder.create(Dialects.mysql(5), "x").withRecursive("x", cte));
    }
  }

  @Nested
  @DisplayName("计数")
  class Count {

    @Test
    @DisplayName("简单查询替换列，去除 ORDER BY / LIMIT / 锁")
    void simple() {
      assertFragment(select("u").columns("id").eq("s", 1).orderByDesc("id").limit(10).forUpdate().buildCount(),
          "SELECT count(1) AS cnt FROM u WHERE s = ?", 1);
    }

    @Test
    @DisplayName("GROUP BY / DISTINCT / UNION / 表达式列时包装子查询")
    void wrapped() {
      assertFragment(select("o").columns("uid").eq("s", 1).groupBy("uid").buildCount(),
          "SELECT count(1) AS cnt FROM (SELECT uid FROM o WHERE s = ? GROUP BY uid) AS t_count", 1);
      assertFragment(select("o").distinct().columns("uid").buildCount(),
          "SELECT count(1) AS cnt FROM (SELECT DISTINCT uid FROM o) AS t_count");
      assertFragment(select("x").column("a").union(select("y").column("a")).buildCount(),
          "SELECT count(1) AS cnt FROM (SELECT a FROM x\nUNION\nSELECT a FROM y) AS t_count");
      assertFragment(select("u").column(CaseWhen.create().whenRaw("a > ?", 1).then("x"), "k").eq("s", 2).buildCount(),
          "SELECT count(1) AS cnt FROM (SELECT (CASE WHEN a > ? THEN ? END) AS k FROM u WHERE s = ?) AS t_count",
          1, "x", 2);
    }

    @Test
    @DisplayName("只有 HAVING 时也包装子查询")
    void havingOnly() {
      assertFragment(select("t").havingRaw("COUNT(*) > ?", 5).buildCount(),
          "SELECT count(1) AS cnt FROM (SELECT * FROM t HAVING COUNT(*) > ?) AS t_count", 5);
    }

    @Test
    @DisplayName("WITH 子句保留")
    void withCte() {
      assertFragment(select("x").with("x", select("o").eq("a", 1)).eq("b", 2).buildCount(),
          "WITH x AS (\nSELECT * FROM o WHERE a = ?\n)\nSELECT count(1) AS cnt FROM x WHERE b = ?", 1, 2);
    }
  }

  @Nested
  @DisplayName("表达式、锁与参数")
  class Expressions {

    @Test
    @DisplayName("CASE WHEN 列与排序，参数按 SQL 顺序")
    void caseWhen() {
      assertSql(select("u").column(CaseWhen.create().whenRaw("score >= ?", 90).then("A").orElseRaw("grade"), "lvl")
          .eq("s", 1).orderBy(CaseWhen.create().whenRaw("vip = ?", true).thenRaw("0").orElse(1), false),
          "SELECT (CASE WHEN score >= ? THEN ? ELSE grade END) AS lvl FROM u WHERE s = ?"
              + " ORDER BY (CASE WHEN vip = ? THEN 0 ELSE ? END) DESC",
          90, "A", 1, true, 1);
    }

    @Test
    @DisplayName("标量子查询列与窗口函数")
    void scalarAndWindow() {
      assertSql(select("u").column("id").column(select("o").columnRaw("COUNT(*)").whereRaw("o.uid = u.id").eq("o.s", 2), null),
          "SELECT id, (SELECT COUNT(*) FROM o WHERE (o.uid = u.id) AND o.s = ?) FROM u", 2);
      assertSql(select("e").columnOverRaw("ROW_NUMBER()", WindowSpec.over().partitionBy("dept").orderByDesc("salary"), "rn")
          .columnOverRaw("SUM(x)", WindowSpec.over().orderByAsc("d").frameRaw("ROWS UNBOUNDED PRECEDING"), "acc"),
          "SELECT ROW_NUMBER() OVER (PARTITION BY dept ORDER BY salary DESC) AS rn,"
              + " SUM(x) OVER (ORDER BY d ASC ROWS UNBOUNDED PRECEDING) AS acc FROM e");
      assertEquals("OVER ()", WindowSpec.over().toString());
      assertEquals("OVER (PARTITION BY a ORDER BY b ROWS 1 PRECEDING)",
          WindowSpec.over().partitionBy("a").orderByRaw("b").frameRaw("ROWS 1 PRECEDING").toSql());
    }

    @Test
    @DisplayName("行锁")
    void locks() {
      assertSql(select("q").eq("s", 0).limit(1).forUpdateSkipLocked(),
          "SELECT * FROM q WHERE s = ? LIMIT 1 FOR UPDATE SKIP LOCKED", 0);
      assertSql(select("q").forUpdateNoWait(), "SELECT * FROM q FOR UPDATE NOWAIT");
      assertSql(SelectSqlBuilder.create(pg, "q").forShare(), "SELECT * FROM q FOR SHARE");
      assertSql(select("q").lock(LockMode.FOR_UPDATE, null), "SELECT * FROM q FOR UPDATE");
      final Dialect mysql57 = Dialects.mysql(5);
      assertSql(SelectSqlBuilder.create(mysql57, "q").forShare(), "SELECT * FROM q LOCK IN SHARE MODE");
      assertThrows(UnsupportedOperationException.class,
          () -> SelectSqlBuilder.create(mysql57, "q").lock(LockMode.FOR_UPDATE, LockWait.SKIP_LOCKED).build());
    }

    @Test
    @DisplayName("所有子句参数按 SQL 顺序合并")
    void fullParamOrder() {
      final SelectSqlBuilder q = select("u").with("c", select("x").eq("cx", "w"))
          .column(CaseWhen.create().whenRaw("a = ?", "s").then("t"), "k").eq("u.s", "where")
          .in("u.id", List.of("in1", "in2")).groupBy("k").havingRaw("COUNT(*) > ?", "having")
          .union(select("v").eq("vx", "union")).orderBy(CaseWhen.create().whenRaw("b = ?", "o").then(1), true);
      assertSql(q, "WITH c AS (\nSELECT * FROM x WHERE cx = ?\n)\n"
          + "SELECT (CASE WHEN a = ? THEN ? END) AS k FROM u WHERE u.s = ? AND u.id IN (?, ?) GROUP BY k"
          + " HAVING COUNT(*) > ?\nUNION\nSELECT * FROM v WHERE vx = ? ORDER BY (CASE WHEN b = ? THEN ? END) ASC",
          "w", "s", "t", "where", "in1", "in2", "having", "union", "o", 1);
      final SqlFragment f = q.build();
      assertEquals(f.sql(), q.getSql());
      assertEquals(f.params(), List.of(q.getParams()));
      assertEquals(f.params().size(), q.getParamCount());
      assertEquals(f.sql(), q.toString());
    }

    @Test
    @DisplayName("参数超过方言上限时提前报错")
    void maxParams() {
      final List<Integer> ids = new ArrayList<>();
      IntStream.range(0, 65536).forEach(ids::add);
      assertThrows(IllegalStateException.class, () -> select("t").in("id", ids).build());
      assertTrue(select("t").in("id", ids).toString().contains("invalid"));
    }
  }
}
