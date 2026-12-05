package com.hmp.platform

/**
 * Kotlin/Native 单线程隔离模型下，`@Synchronized` 为空注解（无 JVM monitor 概念）。
 * 与 iOS 的 actual 同形。
 */
actual annotation class Synchronized
