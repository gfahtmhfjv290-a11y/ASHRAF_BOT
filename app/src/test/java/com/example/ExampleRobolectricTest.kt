package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppLanguage
import com.example.model.GiftCatalogItem
import com.example.model.GiftCurrency
import com.example.model.LanguagePrefs
import com.example.model.RouletteCatalog
import com.example.model.WorldCountries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ديوان الأصدقاء", appName)
    }

    @Test
    fun `roulette catalog tiers and points gifts match specification`() {
        val tier1 = RouletteCatalog.tiers.first { it.entryPoints == 1_000L }
        assertEquals(3_600L, tier1.winnerPrizePoints)
        val tier50k = RouletteCatalog.tiers.first { it.entryPoints == 50_000L }
        assertEquals(100_000L, tier50k.winnerPrizePoints)

        assertTrue(GiftCatalogItem.SUPER_CAR.currency == GiftCurrency.POINTS)
        assertTrue(GiftCatalogItem.FALCON.isGlobalBroadcast)
        assertTrue(WorldCountries.all.size >= 100)
    }

    @Test
    fun `language preferences allow hiding Arabic and English`() {
        val filtered = LanguagePrefs(
            selected = AppLanguage.TR,
            includeArabic = false,
            includeEnglish = false
        ).availableLanguages()
        assertFalse(filtered.contains(AppLanguage.AR))
        assertFalse(filtered.contains(AppLanguage.EN))
        assertTrue(filtered.contains(AppLanguage.TR))
    }

    @Test
    fun `account password helper hashes and verifies salted passwords`() {
        val hash = com.example.data.AccountPasswordHelper.hashPassword("viola2026")
        assertTrue(hash.contains(":"))
        assertTrue(com.example.data.AccountPasswordHelper.verifyPassword("viola2026", hash))
        assertFalse(com.example.data.AccountPasswordHelper.verifyPassword("wrongpass", hash))
    }

    @Test
    fun `account recovery contact helpers validate email and phone formats`() {
        assertTrue(com.example.data.AccountPasswordHelper.isValidEmailFormat("sayhgf8@gmail.com"))
        assertFalse(com.example.data.AccountPasswordHelper.isValidEmailFormat("invalid-email"))
        assertEquals(
            "+9647701234567",
            com.example.data.AccountPasswordHelper.buildE164Phone("+964", "07701234567")
        )
        assertTrue(
            com.example.data.AccountPasswordHelper.phonesMatch("+9647701234567", "07701234567")
        )
    }

    @Test
    fun `version 7_0 and vip level progression are active`() {
        assertEquals("7.0", BuildConfig.VERSION_NAME)
        assertEquals(70, BuildConfig.VERSION_CODE)
        assertEquals(1, com.example.ui.components.computeVipLevel(0L))
        assertEquals(5, com.example.ui.components.computeVipLevel(200_000L))
        assertEquals(10, com.example.ui.components.computeVipLevel(5_000_000L))
    }
}
