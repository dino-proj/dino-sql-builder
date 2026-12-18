// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import cn.dinodev.sql.JsonPath;
import cn.dinodev.sql.NullsOrder;
import cn.dinodev.sql.Oper;
import cn.dinodev.sql.SqlBuilder;
import cn.dinodev.sql.SqlFragment;
import cn.dinodev.sql.builder.CaseWhen;
import cn.dinodev.sql.builder.DeleteSqlBuilder;
import cn.dinodev.sql.builder.InsertSqlBuilder;
import cn.dinodev.sql.builder.SelectSqlBuilder;
import cn.dinodev.sql.builder.UpdateSqlBuilder;
import cn.dinodev.sql.builder.WindowSpec;
import cn.dinodev.sql.dialect.Dialect;
import cn.dinodev.sql.dialect.MariaDBDialect;
import cn.dinodev.sql.dialect.MysqlDialect;
import cn.dinodev.sql.dialect.PostgreSQLDialect;

/**
 * 在真实数据库上执行生成的 SQL。按环境变量启用（未设置的数据库跳过）：
 * <pre>
 * DINO_IT_PG_URL=jdbc:postgresql://127.0.0.1:55433/dino          DINO_IT_PG_PASSWORD=test
 * DINO_IT_MYSQL_URL=jdbc:mysql://127.0.0.1:53306/dino            DINO_IT_MYSQL_PASSWORD=test
 * DINO_IT_MARIADB_URL=jdbc:mariadb://127.0.0.1:53307/dino        DINO_IT_MARIADB_PASSWORD=test
 * </pre>
 */
@DisplayName("真实数据库执行")
class DatabaseExecutionTest {

  static Stream<Arguments> databases() {
    final List<Arguments> list = new ArrayList<>();
    for (String db : List.of("PG", "MYSQL", "MARIADB")) {
      final String url = System.getenv("DINO_IT_" + db + "_URL");
      if (url != null && !url.isBlank()) {
        list.add(Arguments.of(db, url, System.getenv().getOrDefault("DINO_IT_" + db + "_USER",
            "PG".equals(db) ? "postgres" : "root"), System.getenv("DINO_IT_" + db + "_PASSWORD")));
      }
    }
    if (list.isEmpty()) {
      list.add(Arguments.of("NONE", null, null, null));
    }
    return list.stream();
  }

  private static Connection open(final String db, final String url, final String user, final String password)
      throws SQLException {
    Assumptions.assumeTrue(url != null, "no database configured");
    return DriverManager.getConnection(url, user, password);
  }

  private static int exec(final Connection con, final SqlBuilder sql) throws SQLException {
    final SqlFragment f = sql.build();
    try (PreparedStatement ps = prepare(con, f)) {
      return ps.executeUpdate();
    }
  }

  private static List<Map<String, Object>> query(final Connection con, final SqlBuilder sql) throws SQLException {
    return query(con, sql.build());
  }

  private static List<Map<String, Object>> query(final Connection con, final SqlFragment f) throws SQLException {
    try (PreparedStatement ps = prepare(con, f); ResultSet rs = ps.executeQuery()) {
      final List<Map<String, Object>> rows = new ArrayList<>();
      final int n = rs.getMetaData().getColumnCount();
      while (rs.next()) {
        final Map<String, Object> row = new java.util.LinkedHashMap<>();
        for (int i = 1; i <= n; i++) {
          row.put(rs.getMetaData().getColumnLabel(i).toLowerCase(java.util.Locale.ROOT), rs.getObject(i));
        }
        rows.add(row);
      }
      return rows;
    }
  }

  private static PreparedStatement prepare(final Connection con, final SqlFragment f) throws SQLException {
    final PreparedStatement ps = con.prepareStatement(f.sql());
    for (int i = 0; i < f.params().size(); i++) {
      ps.setObject(i + 1, f.params().get(i));
    }
    return ps;
  }

  private static long num(final Object value) {
    return ((Number) value).longValue();
  }

  private static void ddl(final Connection con, final boolean pg) throws SQLException {
    try (Statement st = con.createStatement()) {
      st.execute("DROP TABLE IF EXISTS it_order");
      st.execute("DROP TABLE IF EXISTS it_user");
      final String id = pg ? "BIGSERIAL PRIMARY KEY" : "BIGINT AUTO_INCREMENT PRIMARY KEY";
      final String json = pg ? "JSONB" : "JSON";
      st.execute("CREATE TABLE it_user (id " + id + ", name VARCHAR(64) NOT NULL UNIQUE, level VARCHAR(16),"
          + " score INT, note VARCHAR(64), profile " + json + ", " + (pg ? "\"order\"" : "`order`") + " INT)");
      st.execute("CREATE TABLE it_order (id " + id + ", uid BIGINT, amount INT, status VARCHAR(16))");
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("databases")
  @DisplayName("方言识别、INSERT / UPSERT / SELECT / UPDATE / DELETE / JSON / CTE / 窗口 / 锁")
  void executes(final String db, final String url, final String user, final String password) throws Exception {
    try (Connection con = open(db, url, user, password)) {
      final Dialect d = Dialect.fromConnection(con);
      switch (db) {
        case "PG" -> assertInstanceOf(PostgreSQLDialect.class, d);
        case "MARIADB" -> assertInstanceOf(MariaDBDialect.class, d);
        default -> assertEquals(MysqlDialect.class, d.getClass());
      }
      final boolean pg = d instanceof PostgreSQLDialect;
      final String orderCol = pg ? "\"order\"" : "`order`";
      ddl(con, pg);

      // INSERT：逐列、批量、upsert
      assertEquals(1, exec(con, InsertSqlBuilder.create(d, "it_user").set("name", "a").set("level", "VIP")
          .set("score", 90).setJson("profile", "{\"city\": \"sh\", \"tmp\": 1}").set(orderCol, 1)));
      assertEquals(3, exec(con, InsertSqlBuilder.create(d, "it_user").columns("name", "level", "score", "note")
          .values("b", "N", 60, "50%_off").values("c", null, null, "x").values("d", "N", 75, null)));
      exec(con, InsertSqlBuilder.create(d, "it_user").set("name", "a").set("score", 95)
          .onConflictDoUpdate(List.of("name"), "score"));
      exec(con, InsertSqlBuilder.create(d, "it_user").set("name", "b").set("score", 1).onConflictDoNothing("name"));
      final var scores = query(con, SelectSqlBuilder.create(d, "it_user").columns("name", "score")
          .in("name", List.of("a", "b")).orderByAsc("name"));
      assertEquals(95L, num(scores.get(0).get("score")));
      assertEquals(60L, num(scores.get(1).get("score")));

      // SELECT：anyOf / allOf、IN、LIKE 转义、BETWEEN、NULL 排序、分页、计数、正则
      assertEquals(List.of("a", "d"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .anyOf(g -> g.eq("level", "VIP").allOf(h -> h.eq("level", "N").gt("score", 70))).orderByAsc("name"))));
      assertEquals(List.of("b"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .like("note", "50%_"))));
      assertTrue(query(con, SelectSqlBuilder.create(d, "it_user").in("name", List.of())).isEmpty());
      assertEquals(List.of("b", "d"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .between("score", 60, 80).orderByAsc("name"))));
      assertEquals("c", names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .orderBy("score", true, NullsOrder.NULLS_FIRST).limit(1))).get(0));
      assertEquals(List.of("c"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .orderByAsc("name").page(2, 1).offset(2))));
      final SelectSqlBuilder grouped = SelectSqlBuilder.create(d, "it_user").column("level")
          .columnRawAs("COUNT(*)", "cnt").isNotNull("level").groupBy("level").havingCount(Oper.GTE, 1);
      assertEquals(2L, num(query(con, grouped.buildCount()).get(0).get("cnt")));
      assertEquals(List.of("a", "b"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .regexp("name", "^[ab]$").orderByAsc("name"))));
      assertEquals(1L, num(query(con, SelectSqlBuilder.create(d, "it_user").column(orderCol, "o")
          .eq("name", "a")).get(0).get("o")));

      // CASE / 窗口函数 / CTE / UNION / 子查询
      final var ranked = query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .column(CaseWhen.create().when("score", Oper.GTE, 90).then("A").orElse("B"), "grade")
          .columnOverRaw("ROW_NUMBER()", WindowSpec.over().orderByDesc("score"), "rn")
          .isNotNull("score").orderByAsc("name"));
      assertEquals("A", ranked.get(0).get("grade"));
      assertEquals(1L, num(ranked.get(0).get("rn")));
      final var cte = SelectSqlBuilder.create(d, "top_users").column("name")
          .with("top_users", SelectSqlBuilder.create(d, "it_user").column("name").gte("score", 75))
          .unionAll(SelectSqlBuilder.create(d, "it_user").column("name").eq("name", "c"));
      assertEquals(3, query(con, cte).size());
      exec(con, InsertSqlBuilder.create(d, "it_order").columns("uid", "amount", "status")
          .select(SelectSqlBuilder.create(d, "it_user").column("id").columnRaw("10").columnRaw("'new'")
              .in("name", List.of("a", "b"))));
      assertEquals(List.of("a", "b"), names(query(con, SelectSqlBuilder.create(d, "it_user").column("name")
          .in("id", SelectSqlBuilder.create(d, "it_order").column("uid")).orderByAsc("name"))));
      assertEquals(2, query(con, SelectSqlBuilder.create(d, "it_user", "u").column("u.name")
          .innerJoin("it_order", "o", "o.uid", "u.id").eq("o.status", "new")).size());

      // UPDATE：算术、JSON、多表更新、LIMIT；行锁
      exec(con, UpdateSqlBuilder.create(d, "it_user").increment("score", 5).eq("name", "b"));
      exec(con, UpdateSqlBuilder.create(d, "it_user").jsonb("profile", ops -> ops.merge("{\"vip\": true}")
          .setPath(JsonPath.of("city"), "\"bj\"").removeKey("tmp")).eq("name", "a"));
      final String profile = String.valueOf(query(con, SelectSqlBuilder.create(d, "it_user").column("profile")
          .eq("name", "a")).get(0).get("profile"));
      assertTrue(profile.contains("bj") && profile.contains("vip") && !profile.contains("tmp"), profile);
      if (d.supportsUpdateJoin()) {
        exec(con, UpdateSqlBuilder.create(d, "it_order", "o").innerJoin("it_user", "u", "o.uid", "u.id")
            .set("o.status", "vip").eq("u.level", "VIP"));
      } else {
        exec(con, UpdateSqlBuilder.create(d, "it_order", "o").set("status", "vip").from("it_user", "u")
            .whereRaw("o.uid = u.id").eq("u.level", "VIP"));
      }
      assertEquals(1, query(con, SelectSqlBuilder.create(d, "it_order").eq("status", "vip")).size());
      assertEquals(65L, num(query(con, SelectSqlBuilder.create(d, "it_user").column("score").eq("name", "b"))
          .get(0).get("score")));
      con.setAutoCommit(false);
      assertEquals(1, query(con, SelectSqlBuilder.create(d, "it_user").eq("name", "a").forUpdateSkipLocked())
          .size());
      con.commit();
      con.setAutoCommit(true);
      if (d.supportsReturning()) {
        final var returned = query(con, DeleteSqlBuilder.create(d, "it_order").eq("status", "vip")
            .returning("id", "uid").build());
        assertEquals(1, returned.size());
      } else if (d.supportsUpdateDeleteLimit()) {
        assertEquals(1, exec(con, DeleteSqlBuilder.create(d, "it_order").eq("status", "vip").limit(1)));
      }
      assertEquals(2, exec(con, DeleteSqlBuilder.create(d, "it_user").anyOf(g -> g.isNull("level")
          .eq("name", "d"))));
      assertEquals(2L, num(query(con, SelectSqlBuilder.create(d, "it_user").buildCount()).get(0).get("cnt")));
    }
  }

  private static List<String> names(final List<Map<String, Object>> rows) {
    return rows.stream().map(r -> String.valueOf(r.get("name"))).toList();
  }
}
