// Copyright 2024 dinosdev.cn.
// SPDX-License-Identifier: Apache-2.0

package cn.dinodev.sql;

/**
 * 行锁模式。
 *
 * @author Cody Lu
 * @since 2026-12-17
 */
public enum LockMode {
  /** 排他锁：{@code FOR UPDATE} */
  FOR_UPDATE,
  /** 共享锁：{@code FOR SHARE}（MySQL 5.x 为 {@code LOCK IN SHARE MODE}） */
  FOR_SHARE
}
