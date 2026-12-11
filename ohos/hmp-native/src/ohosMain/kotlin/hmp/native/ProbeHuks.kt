package hmp.native

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.PerformanceAnalysisKit.HiLog.LOG_APP
import platform.PerformanceAnalysisKit.HiLog.LOG_INFO
import platform.PerformanceAnalysisKit.HiLog.OH_LOG_PrintMsg
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_DeleteKeyItem
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_FinishSession
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_GenerateKeyItem
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_GetSdkVersion
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_InitSession
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_IsKeyItemExist
import platform.UniversalKeystoreKit.HuksParamSetApi.OH_Huks_AddParams
import platform.UniversalKeystoreKit.HuksParamSetApi.OH_Huks_BuildParamSet
import platform.UniversalKeystoreKit.HuksParamSetApi.OH_Huks_FreeParamSet
import platform.UniversalKeystoreKit.HuksParamSetApi.OH_Huks_InitParamSet
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_ALG_AES
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_DIGEST_NONE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_KEY_PURPOSE_DECRYPT
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_KEY_PURPOSE_ENCRYPT
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_MODE_GCM
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_PADDING_NONE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_AE_TAG
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_ALGORITHM
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_ASSOCIATED_DATA
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_BLOCK_MODE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_DIGEST
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_KEY_SIZE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_NONCE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_PADDING
import platform.UniversalKeystoreKit.HuksTypeApi.OH_HUKS_TAG_PURPOSE
import platform.UniversalKeystoreKit.HuksTypeApi.OH_Huks_Blob
import platform.UniversalKeystoreKit.HuksTypeApi.OH_Huks_Param
import platform.UniversalKeystoreKit.HuksTypeApi.OH_Huks_ParamSet
import platform.UniversalKeystoreKit.HuksTypeApi.OH_Huks_Result
import platform.posix.memcpy
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

/** 探针专用 alias —— 与 P3-3 生产用的 `hmp.settings.v1` 区分，跑完即删。 */
private const val PROBE_ALIAS = "hmp.probe.v1"

/** OH_HUKS_ERR_CODE_ITEM_NOT_EXIST：IsKeyItemExist 的"不存在"返回值。 */
private const val HUKS_NOT_EXIST = 12000011

/**
 * Phase 3 P3-0 cinterop 尖刺 —— HUKS + hilog 冒烟。
 *
 * 关键发现（写码前已取证）：eazytec Konan 工具链自带 180 个**预编译平台 klib**
 * （`klib/platform/ohos_arm64/`，对应 `konan/platformDef/ohos_arm64/` 下同名
 * def 文件），`platform.UniversalKeystoreKit.*` 与
 * `platform.PerformanceAnalysisKit.HiLog` 开箱即用 —— 不需要项目级 cinterop
 * def，直接 import。
 *
 * 本 fork cinterop 与上游的关键差异（编译期逐个踩出来的）：
 *  - **C 枚举映射成整数 typedef**（knm 里是 `LogLevelVar` 这类 Var 类，无 enum
 *    class）：枚举常量是包顶层 val（`LOG_APP`、`OH_HUKS_TAG_ALGORITHM`），
 *    `LogType.LOG_APP` 这种访问不存在。
 *  - **无 `CPointer.get/set` 下标操作符**（common cinterop knm 里没有）：
 *    字节拷贝走 `memcpy + usePinned/addressOf`，结构体数组元素走
 *    `interpretCPointer(rawValue + i * sizeOf)` 显式算术。
 *  - **结构体按值返回 = `CValue<T>`**：字段访问必须 `useContents { }`。
 *  - `value` / `pointed` / `useContents` / `usePinned` 全是 cinterop 的**扩展**，
 *    必须显式 import（`ref.value` 不 import 直接编译错）。
 *  - 指针形参传 `.ptr`，placed struct 本体不是 `CValuesRef`。
 *  - `OH_Huks_ParamSet **` 出参用 `allocPointerTo`（无 `OH_Huks_ParamSetVar`）。
 *  - **Kotlin 块注释可嵌套**：KDoc 里出现"斜杠紧跟星号"的通配路径字面量
 *    会开一层永不闭合的嵌套注释，报"Unclosed comment"在文件尾。
 *
 * 探针覆盖（全在 app 进程）：
 *  1. `OH_LOG_PrintMsg`（非变参，since 18）从 Kotlin 直打 hilog
 *  2. `OH_Huks_GetSdkVersion` —— huks 服务可达
 *  3. AES-256-GCM 密钥生成（InitParamSet/AddParams/BuildParamSet 参数机制）
 *  4. IsKeyItemExist / DeleteKeyItem 生命周期
 *  5. **GCM 加解密回环**（InitSession→FinishSession）—— 把 P3-3
 *     SecureStorageHelper 的核心风险一次探掉：nonce/AAD blob 参数、
 *     handle(8B) 形态、out blob size 回写
 *  6. **GCM 解密双料要求**（官方 AES/GCM/NoPadding 案例，dec InitSession
 *     401 的根因）：解密参数集必须带 `OH_HUKS_TAG_AE_TAG`（16B 认证标签），
 *     且 FinishSession 的 inData 只传密文本体（tag 已拆进参数集）；
 *     加密输出布局 = 密文 ‖ tag。
 *
 * NDK sysroot 头（API 26）是 9.0 时代扁平 API：handle 是 8 字节 OH_Huks_Blob，
 * IsKeyItemExist 只有两参（存在性靠 errorCode 12000011）。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpProbeHuks")
fun hmpProbeHuks(): String {
    val log = StringBuilder()
    return try {
        memScoped {
            fun chk(r: CValue<OH_Huks_Result>, op: String) {
                val code = r.useContents { errorCode }
                if (code != 0) {
                    val msg = r.useContents { errorMsg?.toKString() }
                    error("huks $op: code=$code msg=${msg ?: "?"}")
                }
            }

            /** 在 scope 里落一份 bytes 并包成 Blob（data 指向 scope 内存，uint8_t* → UByteVar）。 */
            fun newBlob(bytes: ByteArray): OH_Huks_Blob {
                val buf = allocArray<UByteVar>(bytes.size)
                if (bytes.isNotEmpty()) {
                    bytes.usePinned { pinned -> memcpy(buf, pinned.addressOf(0), bytes.size.toULong()) }
                }
                val blob = alloc<OH_Huks_Blob>()
                blob.size = bytes.size.toUInt()
                blob.data = buf
                return blob
            }

            /** 出参 Blob：容量 cap，huks 调用后回写 size。 */
            fun outBlob(cap: Int): OH_Huks_Blob {
                val blob = alloc<OH_Huks_Blob>()
                blob.size = cap.toUInt()
                blob.data = allocArray<UByteVar>(cap)
                return blob
            }

            /** 把 Blob 内容读回 ByteArray（blob.size 是 huks 回写后的实际长度）。 */
            fun readBlob(b: OH_Huks_Blob): ByteArray {
                val n = b.size.toInt()
                val out = ByteArray(n)
                if (n > 0) {
                    val src = b.data ?: error("blob data 为空")
                    out.usePinned { pinned -> memcpy(pinned.addressOf(0), src, n.toULong()) }
                }
                return out
            }

            /** 结构体数组第 index 个元素的 placed 视图（无下标操作符，显式算术）。 */
            fun paramAt(base: CPointer<OH_Huks_Param>, index: Int): OH_Huks_Param {
                val raw = base.rawValue + index * sizeOf<OH_Huks_Param>().toLong()
                return interpretCPointer<OH_Huks_Param>(raw)?.pointed ?: error("interpretCPointer null: $index")
            }

            fun setUint(p: OH_Huks_Param, tag: UInt, v: UInt) {
                p.tag = tag
                p.uint32Param = v
            }

            fun setBlob(p: OH_Huks_Param, tag: UInt, b: OH_Huks_Blob) {
                p.tag = tag
                p.blob.size = b.size
                p.blob.data = b.data
            }

            val paramSetPtrs = mutableListOf<CPointer<CPointerVar<OH_Huks_ParamSet>>>()
            fun buildParamSet(params: CPointer<OH_Huks_Param>, count: UInt): CPointer<OH_Huks_ParamSet> {
                val ref = allocPointerTo<OH_Huks_ParamSet>()
                paramSetPtrs.add(ref.ptr)
                chk(OH_Huks_InitParamSet(ref.ptr), "InitParamSet")
                val ps = ref.value ?: error("InitParamSet 未回写 paramSet 指针")
                chk(OH_Huks_AddParams(ps, params, count), "AddParams")
                chk(OH_Huks_BuildParamSet(ref.ptr), "BuildParamSet")
                return ps
            }

            try {
                // 0. 常量值取证：klib 顶层常量 vs C 头真值（pE=1 pD=2 aes=20 gcm=32）。
                //    已全部核实一致；dec 401 根因不是常量，是缺 OH_HUKS_TAG_AE_TAG（见解密段）。
                val pEnc = OH_HUKS_KEY_PURPOSE_ENCRYPT.toUInt()
                val pDec = OH_HUKS_KEY_PURPOSE_DECRYPT.toUInt()
                log.append(
                    "c[pE=$pEnc pD=$pDec aes=${OH_HUKS_ALG_AES.toUInt()} gcm=${OH_HUKS_MODE_GCM.toUInt()}" +
                        " tP=${OH_HUKS_TAG_PURPOSE.toUInt()} tN=${OH_HUKS_TAG_NONCE.toUInt()}" +
                        " tA=${OH_HUKS_TAG_ASSOCIATED_DATA.toUInt()}]; ",
                )
                val encPurpose = if (pEnc == 1u) {
                    pEnc
                } else {
                    log.append("FIXpE(1); ")
                    1u
                }
                val decPurpose = if (pDec == 2u) {
                    pDec
                } else {
                    log.append("FIXpD(2); ")
                    2u
                }

                // 1. hilog 直连（OH_LOG_Print 是 C 变参，用非变参的 PrintMsg 避开映射不确定性）
                OH_LOG_PrintMsg(LOG_APP, LOG_INFO, 0x3200u, "HmpNative", "HUKS probe from Kotlin/Native")
                log.append("hilog=ok; ")

                // 2. GetSdkVersion —— Blob 进出，huks 服务可达性
                val verBlob = outBlob(64)
                chk(OH_Huks_GetSdkVersion(verBlob.ptr), "GetSdkVersion")
                log.append("sdk=${verBlob.data?.reinterpret<ByteVar>()?.toKString() ?: "?"}; ")

                // 3. 密钥参数（AES-256 / ENCRYPT|DECRYPT / GCM / NO_PADDING）
                val aliasBlob = newBlob(PROBE_ALIAS.encodeToByteArray())
                val genParams = allocArray<OH_Huks_Param>(6)
                setUint(paramAt(genParams, 0), OH_HUKS_TAG_ALGORITHM.toUInt(), OH_HUKS_ALG_AES.toUInt())
                setUint(
                    paramAt(genParams, 1),
                    OH_HUKS_TAG_PURPOSE.toUInt(),
                    (encPurpose or decPurpose),
                )
                setUint(paramAt(genParams, 2), OH_HUKS_TAG_KEY_SIZE.toUInt(), 256u)
                setUint(paramAt(genParams, 3), OH_HUKS_TAG_PADDING.toUInt(), OH_HUKS_PADDING_NONE.toUInt())
                setUint(paramAt(genParams, 4), OH_HUKS_TAG_DIGEST.toUInt(), OH_HUKS_DIGEST_NONE.toUInt())
                setUint(paramAt(genParams, 5), OH_HUKS_TAG_BLOCK_MODE.toUInt(), OH_HUKS_MODE_GCM.toUInt())
                val genParamSet = buildParamSet(genParams, 6u)

                // 残留清理（上次探针崩溃会留下密钥）
                val rExist0 = OH_Huks_IsKeyItemExist(aliasBlob.ptr, genParamSet)
                when (rExist0.useContents { errorCode }) {
                    0 -> {
                        log.append("exist0=leftover; ")
                        chk(OH_Huks_DeleteKeyItem(aliasBlob.ptr, genParamSet), "DeleteKeyItem(leftover)")
                    }

                    HUKS_NOT_EXIST -> log.append("exist0=false; ")

                    else -> error("IsKeyItemExist: code=${rExist0.useContents { errorCode }}")
                }

                // 4. 生成 + 存在性（第三参 paramSetOut 传 null）
                chk(OH_Huks_GenerateKeyItem(aliasBlob.ptr, genParamSet, null), "GenerateKeyItem")
                check(OH_Huks_IsKeyItemExist(aliasBlob.ptr, genParamSet).useContents { errorCode } == 0) {
                    "生成后应存在"
                }
                log.append("gen=ok exist1=true; ")

                // 5. GCM 回环：nonce/AAD 固定（探针不管随机性，那是 P3-3 的事）
                val nonceBlob = newBlob("0123456789ab".encodeToByteArray()) // 12B
                val aadBlob = newBlob("hmp-probe-aad".encodeToByteArray())
                val plainBytes = "HMP-HUKS-SMOKE-PLAINTEXT".encodeToByteArray() // 24B
                val plainBlob = newBlob(plainBytes)

                /** 加解密通用 7 参（ALG/PURPOSE/KEY_SIZE/PADDING/BLOCK_MODE/NONCE/AAD）。 */
                fun fillCommon(base: CPointer<OH_Huks_Param>, purpose: UInt) {
                    setUint(paramAt(base, 0), OH_HUKS_TAG_ALGORITHM.toUInt(), OH_HUKS_ALG_AES.toUInt())
                    setUint(paramAt(base, 1), OH_HUKS_TAG_PURPOSE.toUInt(), purpose)
                    setUint(paramAt(base, 2), OH_HUKS_TAG_KEY_SIZE.toUInt(), 256u)
                    setUint(paramAt(base, 3), OH_HUKS_TAG_PADDING.toUInt(), OH_HUKS_PADDING_NONE.toUInt())
                    setUint(paramAt(base, 4), OH_HUKS_TAG_BLOCK_MODE.toUInt(), OH_HUKS_MODE_GCM.toUInt())
                    setBlob(paramAt(base, 5), OH_HUKS_TAG_NONCE.toUInt(), nonceBlob)
                    setBlob(paramAt(base, 6), OH_HUKS_TAG_ASSOCIATED_DATA.toUInt(), aadBlob)
                }
                val encParams = allocArray<OH_Huks_Param>(7)
                fillCommon(encParams, encPurpose)
                val encParamSet = buildParamSet(encParams, 7u)

                // 扁平 API 形态：handle 是 8 字节 Blob；无用户认证 → token 空Blob
                val handleBlob = outBlob(8)
                val tokenBlob = alloc<OH_Huks_Blob>()
                tokenBlob.size = 0u
                tokenBlob.data = null

                // 加密
                chk(OH_Huks_InitSession(aliasBlob.ptr, encParamSet, handleBlob.ptr, tokenBlob.ptr), "InitSession(enc)")
                val cipherBlob = outBlob(64)
                chk(OH_Huks_FinishSession(handleBlob.ptr, encParamSet, plainBlob.ptr, cipherBlob.ptr), "FinishSession(enc)")
                val cipher = readBlob(cipherBlob)
                // GCM：密文 24 + tag 16 = 40
                check(cipher.size == plainBytes.size + 16) { "GCM 输出长度 ${cipher.size} ≠ 明文+16" }
                log.append("enc=ok cipher=${cipher.size}B; ")

                // 解密 —— 官方 AES/GCM/NoPadding 案例要求（dec InitSession 401 根因）：
                //  a) GCM 解密参数集必须带 OH_HUKS_TAG_AE_TAG（16B 认证标签）
                //  b) FinishSession 的 inData 只传密文本体，tag 已拆进参数集
                val tagBytes = cipher.copyOfRange(plainBytes.size, cipher.size) // 16B
                val cipherBodyBlob = newBlob(cipher.copyOfRange(0, plainBytes.size))
                val decParams = allocArray<OH_Huks_Param>(8)
                fillCommon(decParams, decPurpose)
                setBlob(paramAt(decParams, 7), OH_HUKS_TAG_AE_TAG, newBlob(tagBytes))
                val decParamSet = buildParamSet(decParams, 8u)

                chk(OH_Huks_InitSession(aliasBlob.ptr, decParamSet, handleBlob.ptr, tokenBlob.ptr), "InitSession(dec)")
                val plainBackBlob = outBlob(64)
                chk(OH_Huks_FinishSession(handleBlob.ptr, decParamSet, cipherBodyBlob.ptr, plainBackBlob.ptr), "FinishSession(dec)")
                val plainBack = readBlob(plainBackBlob)
                check(plainBack contentEquals plainBytes) { "GCM 回环不一致：${plainBack.size}B vs ${plainBytes.size}B" }
                log.append("dec=ok roundtrip=true; ")

                // 6. 删除 + 不存在
                chk(OH_Huks_DeleteKeyItem(aliasBlob.ptr, genParamSet), "DeleteKeyItem")
                check(OH_Huks_IsKeyItemExist(aliasBlob.ptr, genParamSet).useContents { errorCode } == HUKS_NOT_EXIST) {
                    "删除后应不存在"
                }
                log.append("del=ok exist2=false; ")

                log.append("HUKS-PROBE-OK")
                log.toString()
            } finally {
                paramSetPtrs.forEach { OH_Huks_FreeParamSet(it) }
            }
        }
    } catch (e: Throwable) {
        "$log FAIL[${e::class.simpleName}]: ${e.message}"
    }
}
