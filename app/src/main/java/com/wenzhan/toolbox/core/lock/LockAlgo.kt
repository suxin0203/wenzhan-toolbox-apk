package com.wenzhan.toolbox.core.lock

/**
 * 门锁临时密码算法（从 小程序 generatePassword.js / encryptor.js 一比一还原）。
 *
 * 序号语义（全局统一，见 实施计划 §2）：
 *   generate() 的参数 nextIndex = 本次要生成的序号（0..99）。
 *   调用方（仓库层）负责在生成成功后把存储值推进到 (nextIndex + 1) % 100。
 */
object LockAlgo {

    data class Result(
        val nextIndex: Int,
        val random: Int,
        val plain: String,
        val key: String,
        val password: String,
    )

    fun managerKey(managerPassword: String): String {
        require(managerPassword.matches(Regex("\\d{6,12}"))) { "管理员密码须为 6-12 位数字" }
        return (managerPassword + "00000000").substring(0, 8)
    }

    fun buildPlain(nextIndex: Int, random: Int): String {
        require(nextIndex in 0..99) { "序号须在 0..99" }
        require(random in 0..999) { "随机数须在 0..999" }
        val checksum = (1 + nextIndex / 10 + nextIndex % 10 +
            random / 100 + random % 100 / 10 + random % 10) % 100
        return "1" + pad(nextIndex, 2) + pad(random, 3) + pad(checksum, 2)
    }

    /** 两轮逐位取个位运算：第一轮以明文第 3 位为固定因子，第二轮按位序加权。 */
    fun encrypt(plain: String, key: String): String {
        require(plain.length == 8 && key.length == 8)
        val fixed = plain[2] - '0'
        val first = StringBuilder(8)
        for (i in 0 until 8) {
            first.append(if (i == 2) plain[2] else ((plain[i] - '0') + (key[i] - '0') * fixed) % 10)
        }
        val out = StringBuilder(8)
        for (i in 0 until 8) {
            out.append(((first[i] - '0') + (key[i] - '0') * (i + 1)) % 10)
        }
        return out.toString()
    }

    fun generate(managerPassword: String, nextIndex: Int, random: Int): Result {
        val key = managerKey(managerPassword)
        val plain = buildPlain(nextIndex, random)
        return Result(
            nextIndex = nextIndex,
            random = random,
            plain = plain,
            key = key,
            password = encrypt(plain, key),
        )
    }

    private fun pad(value: Int, length: Int): String = value.toString().padStart(length, '0')
}
