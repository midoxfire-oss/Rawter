package com.example.data.network

data class FamilyDnsPreset(
    val id: String,
    val name: String,
    val description: String,
    val primaryDns: String,
    val secondaryDns: String,
)

object ParentalDnsPresets {
    val all: List<FamilyDnsPreset> = listOf(
        FamilyDnsPreset(
            id = "cloudflare_family",
            name = "Cloudflare Family",
            description = "سريع جداً — يحظر المواقع الإباحية والبرمجيات الضارة تلقائياً",
            primaryDns = "1.1.1.3",
            secondaryDns = "1.0.0.3",
        ),
        FamilyDnsPreset(
            id = "adguard_family",
            name = "AdGuard Family",
            description = "يحظر المواقع الإباحية والإعلانات والنوافذ المزعجة + البحث الآمن",
            primaryDns = "94.140.14.15",
            secondaryDns = "94.140.15.16",
        ),
        FamilyDnsPreset(
            id = "opendns_family",
            name = "OpenDNS FamilyShield",
            description = "مشهور ومستقر لحجب المحتوى غير المناسب للأطفال والمراهقين",
            primaryDns = "208.67.222.123",
            secondaryDns = "208.67.220.123",
        ),
        FamilyDnsPreset(
            id = "cleanbrowsing_family",
            name = "CleanBrowsing Family",
            description = "فلترة صارمة للمواقع الإباحية وتفعيل البحث الآمن على Google/YouTube",
            primaryDns = "185.228.168.168",
            secondaryDns = "185.228.169.168",
        ),
    )

    fun byId(id: String): FamilyDnsPreset = all.firstOrNull { it.id == id } ?: all.first()
}
