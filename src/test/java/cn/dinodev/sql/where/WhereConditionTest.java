// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.where;

import static cn.dinodev.sql.testutil.SqlAssert.assertSql;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import cn.dinodev.sql.Oper;
import cn.dinodev.sql.Range;
import cn.dinodev.sql.builder.SelectSqlBuilder;
import cn.dinodev.sql.testutil.Dialects;

@DisplayName("WHERE 条件")
class WhereConditionTest {

  private static SelectSqlBuilder select() {
    return SelectSqlBuilder.create(Dialects.mysql(), "t");
  }

  @Nested
  @DisplayName("比较与空值语义")
  class Comparison {

    @Test
    @DisplayName("比较操作符按 AND 连接，原子条件不加括号")
    void operators() {
      assertSql(select().eq("a", 1).ne("b", 2).gt("c", 3).gte("d", 4).lt("e", 5).lte("f", 6),
          "SELECT * FROM t WHERE a = ? AND b <> ? AND c > ? AND d >= ? AND e < ? AND f <= ?", 1, 2, 3, 4, 5, 6);
    }

    @Test
    @DisplayName("eq/ne 传入 null 生成 IS NULL / IS NOT NULL，其他比较抛异常")
    void nullSemantics() {
      assertSql(select().eq("a", null).ne("b", null).isNull("c").isNotNull("d"),
          "SELECT * FROM t WHERE a IS NULL AND b IS NOT NULL AND c IS NULL AND d IS NOT NULL");
      assertThrows(IllegalArgumentException.class, () -> select().gt("a", null));
      assertThrows(IllegalArgumentException.class, () -> select().where("a", Oper.LIKE, null));
    }

    @Test
    @DisplayName("IfNotNull / IfNotBlank 变体")
    void optionalVariants() {
      assertSql(select().eqIfNotNull("a", null).eqIfNotNull("a", 1).eqIfNotBlank("b", " ").eqIfNotBlank("b", "x")
          .neIfNotNull("c", null).gtIfNotNull("d", null).gteIfNotNull("e", 5).ltIfNotNull("f", null)
          .lteIfNotNull("g", 7),
          "SELECT * FROM t WHERE a = ? AND b = ? AND e >= ? AND g <= ?", 1, "x", 5, 7);
    }

    @Test
    @DisplayName("when 按条件执行一段构建逻辑")
    void when() {
      assertSql(select().when(false, b -> b.eq("a", 1)).when(true, b -> b.eq("b", 2).isNull("c")),
          "SELECT * FROM t WHERE b = ? AND c IS NULL", 2);
    }

    @Test
    @DisplayName("通用 where(column, Oper, value)")
    void generic() {
      assertSql(select().eq("a", 1).where("c", Oper.IS_NULL, null).where("d", Oper.REGEXP, "x"),
          "SELECT * FROM t WHERE a = ? AND c IS NULL AND d REGEXP ?", 1, "x");
      assertThrows(IllegalArgumentException.class, () -> select().eq(" ", 1));
    }
  }

  @Nested
  @DisplayName("IN / BETWEEN")
  class InBetween {

    @Test
    @DisplayName("多值 IN，单值退化为 =")
    void in() {
      assertSql(select().in("a", List.of(1, 2, 3)).in("b", new Object[] { "x" }),
          "SELECT * FROM t WHERE a IN (?, ?, ?) AND b = ?", 1, 2, 3, "x");
    }

    @Test
    @DisplayName("空集合 IN 为 1 = 0，NOT IN 忽略，inIfNotEmpty 忽略")
    void empty() {
      assertSql(select().in("a", List.of()), "SELECT * FROM t WHERE 1 = 0");
      assertSql(select().in("a", (Object[]) null), "SELECT * FROM t WHERE 1 = 0");
      assertSql(select().notIn("a", List.of()).notIn("b", (Object[]) null), "SELECT * FROM t");
      assertSql(select().inIfNotEmpty("a", List.of()).inIfNotEmpty("b", new Object[0]), "SELECT * FROM t");
      assertSql(select().inIfNotEmpty("a", Set.of(1)).inIfNotEmpty("b", new Object[] { 2, 3 }),
          "SELECT * FROM t WHERE a = ? AND b IN (?, ?)", 1, 2, 3);
    }

    @Test
    @DisplayName("NOT IN 与 null 元素（不转换为 IS NULL，与多值语义一致）")
    void notInAndNulls() {
      assertSql(select().notIn("a", new Object[] { 1, 2 }).notIn("b", List.of(3)),
          "SELECT * FROM t WHERE a NOT IN (?, ?) AND b <> ?", 1, 2, 3);
      assertSql(select().in("a", Arrays.asList((Object) null)), "SELECT * FROM t WHERE a = ?", (Object) null);
    }

    @Test
    @DisplayName("通用 where(column, IN/NOT_IN, 集合或数组)")
    void genericIn() {
      assertSql(select().where("a", Oper.IN, List.of(1, 2)).where("b", Oper.NOT_IN, new int[] { 3, 4 }),
          "SELECT * FROM t WHERE a IN (?, ?) AND b NOT IN (?, ?)", 1, 2, 3, 4);
    }

    @Test
    @DisplayName("BETWEEN：单端退化，两端为 null 忽略")
    void between() {
      assertSql(select().between("a", 1, 9), "SELECT * FROM t WHERE a BETWEEN ? AND ?", 1, 9);
      assertSql(select().between("a", 1, null).between("b", null, 9).between("c", (Integer) null, null),
          "SELECT * FROM t WHERE a >= ? AND b <= ?", 1, 9);
      assertSql(select().between("a", Range.of(1, 2)).between("b", (Range<?>) null),
          "SELECT * FROM t WHERE a BETWEEN ? AND ?", 1, 2);
    }

    @Test
    @DisplayName("NOT BETWEEN 与通用 BETWEEN")
    void notBetween() {
      assertSql(select().notBetween("a", 1, 9).notBetween("b", 1, null).notBetween("c", Range.of(null, 5))
          .notBetween("d", (Range<?>) null),
          "SELECT * FROM t WHERE a NOT BETWEEN ? AND ? AND b < ? AND c > ?", 1, 9, 1, 5);
      assertSql(select().where("a", Oper.BETWEEN, List.of(1, 2)), "SELECT * FROM t WHERE a BETWEEN ? AND ?", 1, 2);
      assertThrows(IllegalArgumentException.class, () -> select().where("a", Oper.BETWEEN, 1));
    }
  }

  @Nested
  @DisplayName("LIKE / 正则 / 多列")
  class Like {

    @Test
    @DisplayName("like 系列自动添加通配符")
    void wildcards() {
      assertSql(select().like("a", "x").startsWith("b", "y").endsWith("c", "z").notLike("d", "w")
          .notStartsWith("e", "v").notEndsWith("f", "u"),
          "SELECT * FROM t WHERE a LIKE ? AND b LIKE ? AND c LIKE ? AND d NOT LIKE ? AND e NOT LIKE ? AND f NOT LIKE ?",
          "%x%", "y%", "%z", "%w%", "v%", "%u");
    }

    @Test
    @DisplayName("% _ ! 被转义并附加 ESCAPE；likePattern 不转义")
    void escaping() {
      assertSql(select().like("a", "50%_off!"), "SELECT * FROM t WHERE a LIKE ? ESCAPE '!'", "%50!%!_off!!%");
      assertSql(select().likePattern("a", "A_B%").notLikePattern("b", "%x"),
          "SELECT * FROM t WHERE a LIKE ? AND b NOT LIKE ?", "A_B%", "%x");
    }

    @Test
    @DisplayName("null 或空白值一律忽略（不会扩大结果集）")
    void blankIgnored() {
      assertSql(select().like("a", null).like("a", " ").startsWith("a", "").endsWith("a", null).notLike("a", "")
          .likePattern("a", "").notLikePattern("a", null).regexp("a", " ").notRegexp("a", null)
          .someLike(new String[] { "a" }, ""),
          "SELECT * FROM t");
    }

    @Test
    @DisplayName("正则语法随方言变化")
    void regexp() {
      assertSql(select().regexp("a", "^x").notRegexp("b", "y$"),
          "SELECT * FROM t WHERE a REGEXP ? AND b NOT REGEXP ?", "^x", "y$");
      assertSql(SelectSqlBuilder.create(Dialects.postgres(), "t").regexp("a", "^x").notRegexp("b", "y"),
          "SELECT * FROM t WHERE a ~ ? AND b !~ ?", "^x", "y");
    }

    @Test
    @DisplayName("some：任意列满足，null 规则与单列一致")
    void some() {
      final String[] cols = { "a", "b" };
      assertSql(select().some(cols, Oper.EQ, 1).some(cols, Oper.NE, null),
          "SELECT * FROM t WHERE (a = ? OR b = ?) AND (a IS NOT NULL OR b IS NOT NULL)", 1, 1);
      assertThrows(IllegalArgumentException.class, () -> select().some(cols, Oper.GT, null));
      assertThrows(IllegalArgumentException.class, () -> select().some(cols, Oper.IN, List.of(1)));
      assertThrows(IllegalArgumentException.class, () -> select().some(new String[0], Oper.EQ, 1));
    }

    @Test
    @DisplayName("someLike 系列自动转义")
    void someLike() {
      final String[] cols = { "a", "b" };
      assertSql(select().someLike(cols, "x_y"),
          "SELECT * FROM t WHERE (a LIKE ? ESCAPE '!' OR b LIKE ? ESCAPE '!')", "%x!_y%", "%x!_y%");
      assertSql(select().someStartsWith(cols, "p").someEndsWith(cols, "s"),
          "SELECT * FROM t WHERE (a LIKE ? OR b LIKE ?) AND (a LIKE ? OR b LIKE ?)", "p%", "p%", "%s", "%s");
    }
  }

  @Nested
  @DisplayName("子查询（延迟求值）")
  class SubQuery {

    @Test
    @DisplayName("IN / NOT IN / EXISTS 子查询参数按顺序合并")
    void subQueries() {
      final SelectSqlBuilder sub = SelectSqlBuilder.create(Dialects.mysql(), "o").column("uid").eq("s", 9);
      assertSql(select().eq("k", 1).in("id", sub).notIn("id2", sub).exists(sub).notExistsRaw("SELECT 1 FROM x WHERE x.id = ?", 5)
          .existsRaw("SELECT 1").notExists(sub),
          "SELECT * FROM t WHERE k = ? AND id IN (SELECT uid FROM o WHERE s = ?)"
              + " AND id2 NOT IN (SELECT uid FROM o WHERE s = ?) AND EXISTS (SELECT uid FROM o WHERE s = ?)"
              + " AND NOT EXISTS (SELECT 1 FROM x WHERE x.id = ?) AND EXISTS (SELECT 1)"
              + " AND NOT EXISTS (SELECT uid FROM o WHERE s = ?)",
          1, 9, 9, 9, 5, 9);
    }

    @Test
    @DisplayName("子查询在外层生成时才求值，后续修改会生效")
    void lazy() {
      final SelectSqlBuilder sub = SelectSqlBuilder.create(Dialects.mysql(), "o").column("id");
      final SelectSqlBuilder q = select().in("id", sub);
      sub.eq("late", 1);
      assertSql(q, "SELECT * FROM t WHERE id IN (SELECT id FROM o WHERE late = ?)", 1);
    }

    @Test
    @DisplayName("循环引用与占位符不一致的子查询被拒绝，toString 不抛异常")
    void invalidSubQueries() {
      final SelectSqlBuilder q = select();
      q.in("id", q);
      assertThrows(IllegalStateException.class, q::build);
      org.junit.jupiter.api.Assertions.assertTrue(q.toString().contains("invalid"));
      assertThrows(IllegalArgumentException.class,
          () -> select().exists(cn.dinodev.sql.SqlFragment.of("SELECT 1 WHERE x = ? AND y = ?", 1)).build());
    }

    @Test
    @DisplayName("集合参数在调用时复制")
    void collectionsCopied() {
      final List<Integer> ids = new java.util.ArrayList<>(List.of(1, 2));
      final SelectSqlBuilder q = select().in("id", ids);
      ids.add(3);
      assertSql(q, "SELECT * FROM t WHERE id IN (?, ?)", 1, 2);
    }
  }

  @Nested
  @DisplayName("原始表达式、分组与作用域")
  class Grouping {

    @Test
    @DisplayName("多条件时原始表达式加括号")
    void rawParenthesized() {
      assertSql(select().whereRaw("a = 1 OR b = 2").eq("c", 3), "SELECT * FROM t WHERE (a = 1 OR b = 2) AND c = ?", 3);
      assertSql(select().whereRaw("a = ?", 1), "SELECT * FROM t WHERE a = ?", 1);
      assertSql(select().whereRaw("a = ?", 1).anyOf(g -> g.whereRaw("b > ?", 2).whereRaw("c IS NULL")),
          "SELECT * FROM t WHERE (a = ?) AND ((b > ?) OR (c IS NULL))", 1, 2);
      assertSql(select().eq("a", 1).anyOf(g -> g.whereRaw("b = 1 OR c = 2")),
          "SELECT * FROM t WHERE a = ? AND (b = 1 OR c = 2)", 1);
    }

    @Test
    @DisplayName("占位符与参数数量不一致、空白表达式立即抛异常")
    void placeholderValidation() {
      assertThrows(IllegalArgumentException.class, () -> select().whereRaw("a = ?"));
      assertThrows(IllegalArgumentException.class, () -> select().whereRaw("a = ? AND b = ?", 1));
      assertThrows(IllegalArgumentException.class, () -> select().anyOf(g -> g.whereRaw("a = 1", 2)));
      assertThrows(IllegalArgumentException.class, () -> select().whereRaw(" "));
      final IllegalArgumentException hint = assertThrows(IllegalArgumentException.class,
          () -> SelectSqlBuilder.create(Dialects.postgres(), "t").whereRaw("data ? 'k'"));
      org.junit.jupiter.api.Assertions.assertTrue(hint.getMessage().contains("??"));
      assertSql(select().whereRaw("note = '?' AND c = ?", 1), "SELECT * FROM t WHERE note = '?' AND c = ?", 1);
      assertSql(SelectSqlBuilder.create(Dialects.postgres(), "t").whereRaw("data ?? 'k'"),
          "SELECT * FROM t WHERE data ?? 'k'");
    }

    @Test
    @DisplayName("anyOf / allOf：连接符属于分组，可嵌套；跳过的条件与空组忽略，单条件不加括号")
    void groups() {
      assertSql(select().eq("s", 1).anyOf(g -> g.eq("type", "A").allOf(h -> h.eq("vip", true).gt("score", 90))),
          "SELECT * FROM t WHERE s = ? AND (type = ? OR (vip = ? AND score > ?))", 1, "A", true, 90);
      assertSql(select().eq("s", 1).anyOf(g -> g.like("name", "").like("code", "")).allOf(g -> g.eqIfNotNull("x",
          null)), "SELECT * FROM t WHERE s = ?", 1);
      assertSql(select().anyOf(g -> g.like("name", "").eq("code", "c1")).eq("s", 1),
          "SELECT * FROM t WHERE code = ? AND s = ?", "c1", 1);
      assertSql(select().anyOf(g -> g.in("c", List.of(4, 5)).allOf(h -> h.isNull("d")).anyOf(h -> h.eq("e", 1)
          .eq("f", 2))),
          "SELECT * FROM t WHERE (c IN (?, ?) OR d IS NULL OR (e = ? OR f = ?))", 4, 5, 1, 2);
      assertSql(select().anyOf(g -> g.when(true, h -> h.eq("a", 1)).exists(select().columnRaw("1"))),
          "SELECT * FROM t WHERE (a = ? OR EXISTS (SELECT 1 FROM t))", 1);
    }

    @Test
    @DisplayName("scope 条件在最前，不会被分组内的 OR 绕过；分组内禁止 scope")
    void scope() {
      assertSql(select().anyOf(g -> g.eq("a", 1).whereRaw("b = ?", 2)).scopeRaw("tenant_id = ?", "T1"),
          "SELECT * FROM t WHERE (tenant_id = ?) AND (a = ? OR (b = ?))", "T1", 1, 2);
      assertThrows(UnsupportedOperationException.class, () -> select().anyOf(g -> g.scopeEq("tenant_id", "T2")));
      assertSql(select().scopeEq("tenant_id", "T1").eq("a", 1), "SELECT * FROM t WHERE tenant_id = ? AND a = ?",
          "T1", 1);
      assertSql(select().scopeEq("deleted_at", null), "SELECT * FROM t WHERE deleted_at IS NULL");
      assertThrows(IllegalArgumentException.class, () -> select().scopeRaw(" "));
    }
  }
}
