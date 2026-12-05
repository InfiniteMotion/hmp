package com.hmp.platform

/**
 * Kotlin/Native 单线程隔离模型下，`@Volatile` 为空注解（无需可见性保证）。
 * 与 iOS 的 actual 同形。
 */
actual annotation class Volatile
