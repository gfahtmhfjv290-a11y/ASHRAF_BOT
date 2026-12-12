package com.example.model

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val flag: String,
    val layoutDirection: LayoutDirection
) {
    AR("ar", "العربية", "🇮🇶", LayoutDirection.Rtl),
    EN("en", "English", "🇺🇸", LayoutDirection.Ltr),
    TR("tr", "Türkçe", "🇹🇷", LayoutDirection.Ltr),
    FR("fr", "Français", "🇫🇷", LayoutDirection.Ltr),
    KU("ku", "کوردی", "☀️", LayoutDirection.Rtl);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AR
    }
}

data class LanguagePrefs(
    val selected: AppLanguage = AppLanguage.AR,
    val includeArabic: Boolean = true,
    val includeEnglish: Boolean = true
) {
    fun availableLanguages(): List<AppLanguage> = AppLanguage.entries.filter { lang ->
        when (lang) {
            AppLanguage.AR -> includeArabic
            AppLanguage.EN -> includeEnglish
            else -> true
        }
    }
}

data class LocalizedLabels(
    val lang: AppLanguage,
    val appTitle: String,
    val navHome: String,
    val navRooms: String,
    val navFriends: String,
    val navWallet: String,
    val navProfile: String,
    val pointsLabel: String,
    val gemsLabel: String,
    val wheelOfFortune: String,
    val rouletteTitle: String,
    val dailyReward: String,
    val claimNow: String,
    val claimedToday: String,
    val signOut: String,
    val youWonRound: String,
    val unluckyMessage: String
)

fun localizedLabelsFor(lang: AppLanguage): LocalizedLabels = when (lang) {
    AppLanguage.EN -> LocalizedLabels(
        lang = lang,
        appTitle = "Diwan Al-Asdiqa",
        navHome = "Home",
        navRooms = "Rooms",
        navFriends = "Friends",
        navWallet = "Wallet",
        navProfile = "Profile",
        pointsLabel = "Points",
        gemsLabel = "Gems",
        wheelOfFortune = "Wheel of Fortune",
        rouletteTitle = "Room Roulette",
        dailyReward = "Daily Reward",
        claimNow = "Claim Daily Reward",
        claimedToday = "Claimed Today ✓",
        signOut = "Sign Out",
        youWonRound = "I Have Won The Round!",
        unluckyMessage = "You Were Unlucky"
    )
    AppLanguage.TR -> LocalizedLabels(
        lang = lang,
        appTitle = "Diwan Al-Asdiqa",
        navHome = "Ana Sayfa",
        navRooms = "Odalar",
        navFriends = "Arkadaşlar",
        navWallet = "Cüzdan",
        navProfile = "Profil",
        pointsLabel = "Puan",
        gemsLabel = "Mücevher",
        wheelOfFortune = "Şans Çarkı",
        rouletteTitle = "Oda Ruleti",
        dailyReward = "Günlük Ödül",
        claimNow = "Günlük Ödülü Al",
        claimedToday = "Bugün Alındı ✓",
        signOut = "Çıkış Yap",
        youWonRound = "Turu Kazandım!",
        unluckyMessage = "Şanssızdın"
    )
    AppLanguage.FR -> LocalizedLabels(
        lang = lang,
        appTitle = "Diwan Al-Asdiqa",
        navHome = "Accueil",
        navRooms = "Salons",
        navFriends = "Amis",
        navWallet = "Portefeuille",
        navProfile = "Profil",
        pointsLabel = "Points",
        gemsLabel = "Gemmes",
        wheelOfFortune = "Roue de Fortune",
        rouletteTitle = "Roulette du Salon",
        dailyReward = "Récompense",
        claimNow = "Récupérer",
        claimedToday = "Reçu ✓",
        signOut = "Déconnexion",
        youWonRound = "J'ai gagné la manche!",
        unluckyMessage = "Pas de chance"
    )
    AppLanguage.KU -> LocalizedLabels(
        lang = lang,
        appTitle = "دیوانی هاوڕێیان",
        navHome = "سەرەکی",
        navRooms = "ژوورەکان",
        navFriends = "هاوڕێیان",
        navWallet = "جزدان",
        navProfile = "هەژمار",
        pointsLabel = "خاڵ",
        gemsLabel = "گەوهەر",
        wheelOfFortune = "چەرخی بەخت",
        rouletteTitle = "ڕۆلێتی ژوور",
        dailyReward = "خەڵاتی ڕۆژانە",
        claimNow = "وەرگرتنی خەڵات",
        claimedToday = "وەرگیرا ✓",
        signOut = "چوونەدەرەوە",
        youWonRound = "من گەڕەکەم بردەوە!",
        unluckyMessage = "بەختت نەبوو"
    )
    AppLanguage.AR -> LocalizedLabels(
        lang = lang,
        appTitle = "ديوان الأصدقاء",
        navHome = "الرئيسية",
        navRooms = "الغرف",
        navFriends = "الأصدقاء",
        navWallet = "المحفظة",
        navProfile = "حسابي",
        pointsLabel = "نقطة",
        gemsLabel = "جوهرة",
        wheelOfFortune = "عجلة الحظ",
        rouletteTitle = "روليت الغرفة",
        dailyReward = "المكافأة اليومية",
        claimNow = "استلام المكافأة اليومية",
        claimedToday = "تم الاستلام اليوم ✓",
        signOut = "تسجيل الخروج",
        youWonRound = "لقد فزت بالجولة!",
        unluckyMessage = "لم يحالفك الحظ"
    )
}

val LocalAppLabels = staticCompositionLocalOf { localizedLabelsFor(AppLanguage.AR) }
