package com.wenzhan.toolbox.core.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 升级判定：接口只下发 versionName，语义化比较（'.' 分段数字，段数不齐补 0）。 */
class RemoteConfigUpgradeTest {

    @Test
    fun remoteLower_noUpgrade() {
        assertFalse(RemoteConfigClient.shouldUpgrade("0.1.2", "0.5.3"))
    }

    @Test
    fun remoteEqual_noUpgrade() {
        assertFalse(RemoteConfigClient.shouldUpgrade("0.5.3", "0.5.3"))
    }

    @Test
    fun remoteHigher_upgrade() {
        assertTrue(RemoteConfigClient.shouldUpgrade("0.6.0", "0.5.3"))
        assertTrue(RemoteConfigClient.shouldUpgrade("1.0", "0.5.3"))
        assertTrue(RemoteConfigClient.shouldUpgrade("0.5.4", "0.5.3"))
    }

    @Test
    fun segmentCountMismatch_paddedWithZero() {
        assertTrue(RemoteConfigClient.shouldUpgrade("0.6", "0.5.3"))   // 0.6.0 > 0.5.3
        assertFalse(RemoteConfigClient.shouldUpgrade("0.5", "0.5.3"))  // 0.5.0 < 0.5.3
    }

    @Test
    fun vPrefixAndGarbage_tolerated() {
        assertTrue(RemoteConfigClient.shouldUpgrade("v0.6.0", "0.5.3"))
        assertFalse(RemoteConfigClient.shouldUpgrade("", "0.5.3"))     // 接口没填版本名不弹
        assertFalse(RemoteConfigClient.shouldUpgrade("abc", "0.5.3"))  // 非法版本名不弹
    }
}
