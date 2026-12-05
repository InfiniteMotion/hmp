/*
 * Copyright 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package androidx.collection.internal

import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.createCleaner

/**
 * Wrapper for platform.posix.PTHREAD_MUTEX_RECURSIVE which is represented as kotlin.Int on darwin
 * platforms and kotlin.UInt on linuxX64 See: // https://youtrack.jetbrains.com/issue/KT-41509
 *
 * ⚠ ohos 移植改动：上游结构是 `nativeMain`(expect) → `linuxMain`/`darwinMain`(actual) 两级，
 * 而 ohos 不是标准 family、只有 `ohosMain` 一层。把 expect 与 actual 压到同一源集会报
 * `'expect' and corresponding 'actual' are declared in the same module`。
 * 所以这里**删掉 expect 声明**，actual 直接在同源集实现（见 Lock.linux.kt / LockImpl.unix.kt）。
 *
 * `internal actual class Lock` 的 expect 在 commonMain（Lock.kt），跨源集，不受影响。
 */
internal actual class Lock actual constructor() {

    private val lockImpl = LockImpl()

    @Suppress("unused") // cleaner must be assigned to a property
    @OptIn(ExperimentalNativeApi::class)
    private val cleaner = createCleaner(lockImpl, LockImpl::destroy)

    actual inline fun <T> synchronizedImpl(block: () -> T): T {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }

        lock()
        return try {
            block()
        } finally {
            unlock()
        }
    }

    fun lock() {
        lockImpl.lock()
    }

    fun unlock() {
        lockImpl.unlock()
    }
}
