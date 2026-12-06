package com.hmp.data.util

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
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
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_DeleteKeyItem
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_FinishSession
import platform.UniversalKeystoreKit.HuksKeyApi.OH_Huks_GenerateKeyItem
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
import platform.posix.getentropy
import platform.posix.memcpy

/** HUKS 里的密钥别名。密钥永不离开 HUKS（不落沙箱文件，区别于 iOS 的 R10 债）。 */
private const val KEY_ALIAS = "hmp.settings.v1"

/** AES-GCM 推荐 nonce 12B、认证 tag 16B。 */
private const val IV_SIZE = 12
private const val TAG_SIZE = 16

/** IsKeyItemExist 的"不存在"errorCode（OH_HUKS_ERR_CODE_ITEM_NOT_EXIST）。 */
private const val HUKS_NOT_EXIST = 12000011

/** 密文落盘格式：Base64(iv ‖ cipher ‖ tag)，无分隔符——与其他端互不可解（现状即如此）。 */

@OptIn(ExperimentalEncodingApi::class, ExperimentalForeignApi::class)
actual object SecureStorageHelper {

    actual fun encrypt(plainText: String): String {
        val plain = plainText.encodeToByteArray()
        val iv = randomBytes(IV_SIZE)
        val cipherAndTag = huksGcm(encrypting = true, iv = iv, data = plain)
        return Base64.encode(iv + cipherAndTag)
    }

    actual fun decrypt(encrypted: String): String {
        val boxed = Base64.decode(encrypted)
        require(boxed.size >= IV_SIZE + TAG_SIZE) { "密文长度不足: ${boxed.size}B" }
        val iv = boxed.copyOfRange(0, IV_SIZE)
        val body = boxed.copyOfRange(IV_SIZE, boxed.size - TAG_SIZE)
        val tag = boxed.copyOfRange(boxed.size - TAG_SIZE, boxed.size)
        return huksGcm(encrypting = false, iv = iv, data = body, tag = tag).decodeToString()
    }
}

/** 内核 CSPRNG（getentropy，单次上限 256B，这里一次 12B 足够）。 */
@OptIn(ExperimentalForeignApi::class)
private fun randomBytes(n: Int): ByteArray {
    val buf = ByteArray(n)
    buf.usePinned { pinned ->
        val r = getentropy(pinned.addressOf(0), n.toULong())
        check(r == 0) { "getentropy 失败: $r" }
    }
    return buf
}

/**
 * GCM 加解密核心（单次短数据，InitSession→FinishSession，无需 UpdateSession）。
 *
 * 加密双料要求（P3-0 探针实证，dec 401 根因）：解密参数集必须带
 * `OH_HUKS_TAG_AE_TAG`（16B 认证标签），且 FinishSession 的 inData 只传密文
 * 本体；加密参数集不带 AE_TAG，输出布局 = 密文 ‖ tag。
 *
 * @param encrypting true=加密（data=明文，返回 cipher‖tag）；false=解密（data=密文本体，tag 必传，返回明文）
 */
@OptIn(ExperimentalForeignApi::class)
private fun huksGcm(encrypting: Boolean, iv: ByteArray, data: ByteArray, tag: ByteArray? = null): ByteArray {
    memScoped {
        fun chk(r: CValue<OH_Huks_Result>, op: String) {
            val code = r.useContents { errorCode }
            if (code != 0) {
                val msg = r.useContents { errorMsg?.toKString() }
                error("huks $op: code=$code msg=${msg ?: "?"}")
            }
        }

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

        fun outBlob(cap: Int): OH_Huks_Blob {
            val blob = alloc<OH_Huks_Blob>()
            blob.size = cap.toUInt()
            blob.data = allocArray<UByteVar>(cap)
            return blob
        }

        fun readBlob(b: OH_Huks_Blob): ByteArray {
            val n = b.size.toInt()
            val out = ByteArray(n)
            if (n > 0) {
                val src = b.data ?: error("blob data 为空")
                out.usePinned { pinned -> memcpy(pinned.addressOf(0), src, n.toULong()) }
            }
            return out
        }

        fun paramAt(base: CPointer<OH_Huks_Param>, index: Int): OH_Huks_Param {
            val raw = base.rawValue + index * sizeOf<OH_Huks_Param>().toLong()
            return interpretCPointer<OH_Huks_Param>(raw)?.pointed ?: error("interpretCPointer null: $index")
        }

        fun setUint(p: OH_Huks_Param, tagVal: UInt, v: UInt) {
            p.tag = tagVal
            p.uint32Param = v
        }

        fun setBlob(p: OH_Huks_Param, tagVal: UInt, b: OH_Huks_Blob) {
            p.tag = tagVal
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
            val aliasBlob = newBlob(KEY_ALIAS.encodeToByteArray())
            val aadBlob = newBlob(KEY_ALIAS.encodeToByteArray())
            val ivBlob = newBlob(iv)
            val dataBlob = newBlob(data)

            // 1. 密钥就位（懒生成，持久在 HUKS）
            fun ensureKey(): CPointer<OH_Huks_ParamSet> {
                val genParams = allocArray<OH_Huks_Param>(6)
                setUint(paramAt(genParams, 0), OH_HUKS_TAG_ALGORITHM.toUInt(), OH_HUKS_ALG_AES.toUInt())
                setUint(
                    paramAt(genParams, 1), OH_HUKS_TAG_PURPOSE.toUInt(),
                    OH_HUKS_KEY_PURPOSE_ENCRYPT.toUInt() or OH_HUKS_KEY_PURPOSE_DECRYPT.toUInt(),
                )
                setUint(paramAt(genParams, 2), OH_HUKS_TAG_KEY_SIZE.toUInt(), 256u)
                setUint(paramAt(genParams, 3), OH_HUKS_TAG_PADDING.toUInt(), OH_HUKS_PADDING_NONE.toUInt())
                setUint(paramAt(genParams, 4), OH_HUKS_TAG_DIGEST.toUInt(), OH_HUKS_DIGEST_NONE.toUInt())
                setUint(paramAt(genParams, 5), OH_HUKS_TAG_BLOCK_MODE.toUInt(), OH_HUKS_MODE_GCM.toUInt())
                val genParamSet = buildParamSet(genParams, 6u)

                val rExist = OH_Huks_IsKeyItemExist(aliasBlob.ptr, genParamSet)
                when (rExist.useContents { errorCode }) {
                    0 -> Unit // 已存在，直接用
                    HUKS_NOT_EXIST -> chk(OH_Huks_GenerateKeyItem(aliasBlob.ptr, genParamSet, null), "GenerateKeyItem")
                    else -> error("IsKeyItemExist: code=${rExist.useContents { errorCode }}")
                }
                return genParamSet
            }
            val genParamSet = ensureKey()

            // 2. 会话参数（enc 7 参 / dec 8 参：+AE_TAG）
            val purpose = if (encrypting) {
                OH_HUKS_KEY_PURPOSE_ENCRYPT.toUInt()
            } else {
                OH_HUKS_KEY_PURPOSE_DECRYPT.toUInt()
            }
            val nParams = if (encrypting) 7 else 8
            val sessionParams = allocArray<OH_Huks_Param>(nParams)
            setUint(paramAt(sessionParams, 0), OH_HUKS_TAG_ALGORITHM.toUInt(), OH_HUKS_ALG_AES.toUInt())
            setUint(paramAt(sessionParams, 1), OH_HUKS_TAG_PURPOSE.toUInt(), purpose)
            setUint(paramAt(sessionParams, 2), OH_HUKS_TAG_KEY_SIZE.toUInt(), 256u)
            setUint(paramAt(sessionParams, 3), OH_HUKS_TAG_PADDING.toUInt(), OH_HUKS_PADDING_NONE.toUInt())
            setUint(paramAt(sessionParams, 4), OH_HUKS_TAG_BLOCK_MODE.toUInt(), OH_HUKS_MODE_GCM.toUInt())
            setBlob(paramAt(sessionParams, 5), OH_HUKS_TAG_NONCE.toUInt(), ivBlob)
            setBlob(paramAt(sessionParams, 6), OH_HUKS_TAG_ASSOCIATED_DATA.toUInt(), aadBlob)
            if (!encrypting) {
                val tagBytes = tag ?: error("解密必须带 tag")
                setBlob(paramAt(sessionParams, 7), OH_HUKS_TAG_AE_TAG.toUInt(), newBlob(tagBytes))
            }
            val sessionParamSet = buildParamSet(sessionParams, nParams.toUInt())

            // 3. InitSession（handle 8B Blob；无用户认证 → token 空 Blob）→ FinishSession
            val handleBlob = outBlob(8)
            val tokenBlob = alloc<OH_Huks_Blob>()
            tokenBlob.size = 0u
            tokenBlob.data = null
            chk(OH_Huks_InitSession(aliasBlob.ptr, sessionParamSet, handleBlob.ptr, tokenBlob.ptr), "InitSession")

            val outCap = if (encrypting) data.size + TAG_SIZE else data.size
            val outData = outBlob(outCap)
            chk(
                OH_Huks_FinishSession(handleBlob.ptr, sessionParamSet, dataBlob.ptr, outData.ptr),
                "FinishSession",
            )
            return readBlob(outData)
        } finally {
            paramSetPtrs.forEach { OH_Huks_FreeParamSet(it) }
        }
    }
}
