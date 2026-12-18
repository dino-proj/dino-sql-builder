// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql.naming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("命名转换")
class NamingConversionTest {

  @Test
  @DisplayName("驼峰转下划线")
  void snake() {
    final NamingConversion snake = NamingConversion.ofSnake();
    assertEquals("user_name", snake.convertColumnName("userName"));
    assertEquals("user_orders", snake.convertTableName("UserOrders"));
    assertEquals("url", snake.convertColumnName("URL"));
    assertEquals("a_b", snake.convertColumnName("_aB"));
    assertNull(snake.convertColumnName(null));
  }

  @Test
  @DisplayName("下划线转驼峰")
  void camel() {
    final NamingConversion camel = NamingConversion.ofCamel();
    assertEquals("userName", camel.convertColumnName("user_name"));
    assertEquals("userOrders", camel.convertTableName("USER_ORDERS"));
    assertEquals("aB", camel.convertColumnName("a_b"));
    assertEquals("id", camel.convertColumnName("_id"));
    assertEquals(" ", camel.convertColumnName(" "));
    assertNull(camel.convertColumnName(null));
  }

  @Test
  @DisplayName("Nop 不转换")
  void nop() {
    assertSame(NamingConversion.ofNop(), NamingConversion.Nop.INST);
    assertEquals("userName", NamingConversion.ofNop().convertColumnName("userName"));
    assertEquals("T", NamingConversion.ofNop().convertTableName("T"));
  }

  @Test
  @DisplayName("缓存可并发访问且超过上限后仍返回正确结果")
  void concurrent() {
    final NamingConversion snake = new SnakeNamingConversion();
    IntStream.range(0, 6000).parallel()
        .forEach(i -> assertEquals("col_" + i + "_x", snake.convertColumnName("col_" + i + "X")));
  }
}
