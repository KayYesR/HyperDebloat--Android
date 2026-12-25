package io.github.kayyesr.hyperdebloat.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Rule-based classifier (Get-PhoneVerdict, Get-Category, Get-Rating, Get-OrdinaryRow, Get-Classification). */
object Classifier {

    /** Everyday apps that are never ticked for you, even when rated GREEN or when the phone shows no icon for them. */
    val KEEP_UNTICKED = setOf(
        "com.google.android.youtube",      // YouTube
        "com.android.chrome",              // Google Chrome
        "com.google.ar.lens",              // Google Lens
        "com.google.android.apps.tachyon", // Google Meet
        "com.whatsapp",                    // WhatsApp
        "com.instagram.android",           // Instagram
        "com.google.android.apps.docs",    // Google Drive
        "com.google.android.gm",           // Gmail
    )

    /**
     * Apps few people use, ticked for the user in Remove junk even though they have an icon. They are still named
     * in the confirmation. Rated Risky or Unsafe on this phone = not ticked.
     */
    val PRE_TICKED = setOf(
        "com.google.android.videos",                 // Google TV
        "com.google.android.apps.subscriptions.red", // Google One
        "com.mi.global.shop",                        // Mi Store
        "com.netflix.mediaclient",                   // Netflix
        "in.amazon.mshop.android.shopping",          // Amazon (lower case, as all lookups)
    )

    /** A package that came with HyperOS 4 / Android 17 and that no list knows yet. */
    class NewPackage(val minTier: Int, val desc: String)

    /** Lowest rating and a description for new HyperOS 4 packages; without this they would only say "unknown". */
    val NEW_IN_HYPEROS4 = mapOf(
        "com.xiaomi.apn" to NewPackage(4, "Carrier settings for mobile data (APN)."),
        "com.xiaomi.ecc" to NewPackage(4, "Carrier settings for emergency call numbers. Runs as part of the phone system."),
        "com.xiaomi.carrierconfig" to NewPackage(4, "Carrier settings for calls and mobile data."),
        "com.android.server.telecomui" to NewPackage(4, "Android's own screens for calls and blocked numbers."),
        "com.android.contactspicker" to NewPackage(3, "Android's contact picker: lets an app ask for one contact instead of all of them."),
        "com.android.webapp.service" to NewPackage(3, "Android service that installs web apps."),
        "com.google.android.verifier" to NewPackage(3, "Google's developer verification, used when apps are installed."),
        "com.android.eyedropper" to NewPackage(2, "Android's colour picker: lets an app pick a colour from the screen."),
        "com.hyper.gallery.plugin" to NewPackage(2, "Add-on for the Gallery app."),
    )

    /** How the essential Google apps are handled: lowest rating allowed, and the advice shown with them. */
    class Essential(val minTier: Int, val note: String)

    val ESSENTIAL_GOOGLE = mapOf(
        "com.android.vending" to Essential(4, "Keep. Needed to install and update apps."),
        "com.google.android.gms" to Essential(4, "Keep. Most apps need Google Play services to work."),
        "com.google.android.googlequicksearchbox" to Essential(3, "Keep. Google search, Assistant and the Discover feed need it."),
        "com.android.chrome" to Essential(1, ""), // advice depends on the default browser, see essentialNote
        "com.google.android.gm" to Essential(1, "Remove only if you don't use Gmail."),
        "com.google.android.youtube" to Essential(1, "Remove only if you don't use YouTube."),
        "com.google.android.apps.tachyon" to Essential(1, "Remove only if you don't use Google Meet."),
        "com.google.android.apps.maps" to Essential(1, "Remove only if you don't use Google Maps."),
    )

    /** Sections in the order they are listed. */
    val SECTIONS = listOf(
        "Ads & tracking", "Games", "Media & music", "Xiaomi apps", "Other preinstalled apps", "Google apps",
        "Google services", "Xiaomi & Android services", "Themes & overlays", "Hardware & drivers",
        "Essential Google apps", "Installed during setup", "Your apps",
    )

    /**
     * Android version only: packages HyperDebloat needs while it runs on the phone. Removing one of these
     * mid-run would cut the wireless debugging connection or the pairing screen, so they can never be ticked.
     */
    val NEEDED_ON_PHONE = mapOf(
        "com.android.settings" to "holds the Wireless debugging switch and pairing screen",
        "com.android.shell" to "runs the commands HyperDebloat sends over wireless debugging",
        "com.android.systemui" to "shows the pairing notification",
        "com.android.packageinstaller" to "shows the phone's own uninstall screen",
        "com.google.android.packageinstaller" to "shows the phone's own uninstall screen",
        "com.miui.packageinstaller" to "shows the phone's own uninstall screen",
        "com.android.networkstack" to "keeps the Wi-Fi connection that wireless debugging runs over",
        "com.google.android.networkstack" to "keeps the Wi-Fi connection that wireless debugging runs over",
        "com.android.networkstack.tethering" to "keeps the Wi-Fi connection that wireless debugging runs over",
        "com.google.android.networkstack.tethering" to "keeps the Wi-Fi connection that wireless debugging runs over",
        "com.android.wifi.resources" to "keeps the Wi-Fi connection that wireless debugging runs over",
        "com.google.android.wifi.resources" to "keeps the Wi-Fi connection that wireless debugging runs over",
    )

    /** Locked in every list, Custom included: removing them breaks installing, updating and running most apps. */
    val ALWAYS_KEEP = mapOf(
        "com.android.vending" to "the Play Store installs and updates your apps",
        "com.google.android.gms" to "most apps need Google Play services to work",
    )

    private val I = setOf(RegexOption.IGNORE_CASE)

    class Verdict(
        val tier: Int,
        val why: String,
        val hasHard: Boolean,
        val inUse: Boolean,
        val strong: Boolean,
        val hardware: Boolean,
        val hasIcon: Boolean,
    )

    private fun isHardwarePartition(p: String) = p.equals("vendor", true) || p.equals("odm", true)

    fun phoneVerdict(f: PackageFacts, isSystem: Boolean): Verdict {
        // Only real dependencies affect the rating. How a package is built or signed (platform key,
        // privileged, no icon, system user) is shown for information but does not count against it:
        // on Xiaomi phones nearly every package, junk included, looks like that.
        val hard = ArrayList<String>() // RED: Android itself relies on it
        val dep = ArrayList<String>()  // something relies on it
        val info = ArrayList<String>() // context only
        var strong = false

        if (f.persistent) hard.add("persistent (Android keeps it running)")
        hard.addAll(f.roles)

        if (f.usedBy.isNotEmpty()) {
            val shown = f.usedBy.take(3).joinToString(", ")
            val more = if (f.usedBy.size > 3) " +${f.usedBy.size - 3} more" else ""
            dep.add("in use right now by: $shown$more"); strong = true
        }
        if (f.overlayTarget.isNotEmpty() && f.overlayState == "enabled" &&
            listOf("android", "com.android.systemui", "com.android.settings").any { it.equals(f.overlayTarget, true) }
        ) {
            dep.add("active overlay on ${f.overlayTarget}"); strong = true
        }
        if (f.permHolders.isNotEmpty()) {
            val shown = f.permHolders.take(3).joinToString(", ")
            val more = if (f.permHolders.size > 3) " +${f.permHolders.size - 3} more" else ""
            dep.add("${f.permHolders.size} app(s) hold its permissions: $shown$more")
            if (f.permHolders.size >= 5) strong = true
        }

        if (Regex("^android\\.uid\\.", I).containsMatchIn(f.sharedUser)) info.add("runs as ${f.sharedUser}")
        // Installed with the hardware drivers: never rated green, even if nothing visibly depends on it.
        if (isHardwarePartition(f.partition)) dep.add("installed with the hardware drivers (${f.partition} partition)")
        if (isSystem) {
            if (f.platformSigned) info.add("platform-signed")
            if (f.privileged) info.add("privileged")
            if (!f.hasIcon) info.add("no app icon")
        }

        val tier = when {
            hard.isNotEmpty() -> 4
            strong -> 3
            dep.isNotEmpty() -> 2
            else -> 1
        }
        var why = hard + dep
        if (why.isEmpty()) why = listOf("nothing depends on it")
        val text = why.joinToString("; ") + if (info.isNotEmpty()) "  [info: ${info.joinToString(", ")}]" else ""
        return Verdict(tier, text, hard.isNotEmpty(), f.usedBy.isNotEmpty(), strong, isHardwarePartition(f.partition), f.hasIcon)
    }

    private val rAds = Regex("^(com\\.miui\\.(msa|analytics|daemon|bugreport|hybrid|systemAdSolution|contentcatcher)|com\\.miui\\.android\\.fashiongallery|com\\.mfashiongallery|com\\.glance|com\\.facebook\\.(appmanager|services|system))(\\.|$)", I)
    private val rAdsDesc = Regex("telemetry|ad-serving|advertis|\\bads?\\b|analytics|collects usage data|tracking", I)
    private val rGame = Regex("(^|\\.)(game|games|gamecenter|gamebooster|gametools|gamespace)(\\.|$)|game", I)
    private val rGameDesc = Regex("\\bgames?\\b|gaming", I)
    private val rMedia = Regex("music|player|mivideo|\\.video(\\.|$)|videoplayer|fmradio|\\.radio(\\.|$)|podcast", I)
    private val rMediaDesc = Regex("music|video player|media player|\\bradio\\b|podcast", I)
    private val rXiaomiOrAndroid = Regex("^(android|com\\.android|com\\.google|com\\.miui|com\\.xiaomi|com\\.mi|com\\.mipay|miui|com\\.lbe|com\\.fido|com\\.milink|com\\.duokan|org\\.chromium|org\\.ifaa|cn\\.wps|com\\.unionpay|com\\.gallery|com\\.qualcomm|com\\.qti|org\\.codeaurora|vendor|com\\.mediatek|com\\.mtk|com\\.fingerprints|com\\.goodix|com\\.huaqin|com\\.tencent\\.soter|com\\.debug|com\\.wapi|com\\.wdstechnology|com\\.example)(\\.|$)", I)
    private val rTheme = Regex("(^|\\.)(overlay|theme|icon_pack|navbar|cutout)(\\.|$)|overlay$", I)
    private val rHardware = Regex("^(com\\.qualcomm|com\\.qti|org\\.codeaurora|vendor|com\\.mediatek|com\\.mtk|com\\.fingerprints|com\\.goodix|com\\.huaqin|com\\.tencent\\.soter|com\\.debug|com\\.wapi)(\\.|$)", I)
    private val rGoogle = Regex("^com\\.google\\.|^com\\.android\\.(vending|chrome)$", I)

    /** Which section a package is listed in. It helps people find things; it does not change the rating. */
    fun category(pkg: String, desc: String, icon: Boolean, partition: String): String {
        if (ESSENTIAL_GOOGLE.containsKey(pkg.lowercase())) return "Essential Google apps"
        if (rAds.containsMatchIn(pkg) || rAdsDesc.containsMatchIn(desc)) return "Ads & tracking"
        if (isHardwarePartition(partition) || rHardware.containsMatchIn(pkg)) return "Hardware & drivers"
        if (rTheme.containsMatchIn(pkg)) return "Themes & overlays"
        if (rGame.containsMatchIn(pkg) || rGameDesc.containsMatchIn(desc)) return "Games"
        if (rMedia.containsMatchIn(pkg) || rMediaDesc.containsMatchIn(desc)) return "Media & music"
        if (!rXiaomiOrAndroid.containsMatchIn(pkg)) return "Other preinstalled apps"
        if (rGoogle.containsMatchIn(pkg)) return if (icon) "Google apps" else "Google services"
        if (icon) return "Xiaomi apps"
        return "Xiaomi & Android services"
    }

    /** One group of an online list ("UAD-ng: Recommended") and its packages on this phone. */
    data class ListGroup(val name: String, val pkgs: Set<String>)

    private val GROUP_NAMES = mapOf("phase1_safe" to "Safe", "phase2_advanced" to "Advanced", "phase3_risky" to "Risky",
        "phase4_hidden" to "Hidden", "safe" to "Safe", "caution" to "Caution")

    /**
     * The lists' own groups, for ticking a whole group at once. Groups a list itself calls unsafe are left out:
     * ticking those in one go could stop the phone starting. Locked apps are left out too.
     */
    fun listGroups(rows: List<Row>): List<ListGroup> {
        val groups = HashMap<Triple<Int, Int, String>, LinkedHashSet<String>>()
        for (r in rows) {
            if (r.locked || r.scores.size != RATERS.size) continue
            for (part in r.lists.split(" | ")) {
                val n = RATERS.indexOf(part.substringBefore(": "))
                if (n < 1 || r.scores[n] !in 1..3) continue
                groups.getOrPut(Triple(n, r.scores[n], part.substringAfter(": "))) { LinkedHashSet() }.add(r.pkg)
            }
        }
        return groups.toList().sortedWith(compareBy({ it.first.first }, { it.first.second }, { it.first.third }))
            .map { (k, v) -> ListGroup("${RATERS[k.first]}: ${GROUP_NAMES[k.third] ?: k.third}", v) }
    }

    /** Who rates an app, in the order of [Row.scores]. */
    val RATERS = listOf("Phone", "UAD-ng", "fadeltd", "ovsky")

    private fun scores(phone: Int, src: Map<String, ListEntry>) = listOf(phone) + RATERS.drop(1).map { src[it]?.tier ?: 0 }

    private fun sources(pkg: String, idx: ListIndex): LinkedHashMap<String, ListEntry> {
        val k = pkg.lowercase()
        val src = LinkedHashMap<String, ListEntry>()
        idx.uad[k]?.let { src["UAD-ng"] = it }
        idx.fadeltd[k]?.let { src["fadeltd"] = it }
        idx.ovsky[k]?.let { src["ovsky"] = it }
        return src
    }

    private fun listsSay(src: Map<String, ListEntry>) =
        if (src.isNotEmpty()) src.entries.joinToString(" | ") { "${it.key}: ${it.value.rating}" } else "not in any list"

    fun rating(pkg: String, isSystem: Boolean, idx: ListIndex, facts: Map<String, PackageFacts>): Row? {
        val src = sources(pkg, idx)
        // Only system apps are rated. A non-system app is handled as an ordinary app (ordinaryRow).
        if (!isSystem) return null

        val fresh = if (src.isEmpty()) NEW_IN_HYPEROS4[pkg.lowercase()] else null
        val desc = idx.describe(pkg).ifEmpty { fresh?.desc ?: "" }
        val lists = listsSay(src)
        val f = facts[pkg.lowercase()]
        if (f == null || !f.seen) {
            return Row(Tier.FLAGGED, Tier.FLAGGED.label, pkg, desc, "no data", lists,
                "the phone returned no details for this package - not touched", f,
                category = category(pkg, desc, false, ""), scores = scores(0, src))
        }

        val pv = phoneVerdict(f, isSystem)
        var tier = pv.tier
        val notes = ArrayList<String>()
        notes.add("phone rates it ${Tier.of(pv.tier).colour}")

        if (src.isNotEmpty()) {
            val tiers = src.values.map { it.tier }
            val listMax = tiers.max()
            val allSafe = tiers.all { it == 1 }

            if (listMax > tier) {
                tier = listMax
                notes.add("raised to ${Tier.of(tier).colour}: a list warns about it")
            } else if (allSafe && !pv.hasHard && tier > 1) {
                if (src.size >= 3) {
                    if (pv.strong || pv.hardware) {
                        tier = 2
                        notes.add("lowered to YELLOW: all three lists say junk, but other apps rely on it, so something may stop working")
                    } else {
                        tier = 1
                        notes.add("lowered to GREEN: all three lists agree it is junk and Android does not rely on it")
                    }
                } else if (src.size == 2 && !pv.inUse && !(pv.hardware && tier <= 2)) {
                    tier -= 1
                    notes.add("lowered to ${Tier.of(tier).colour}: both lists that know it say safe")
                } else {
                    notes.add("lists rate it lower; the phone's evidence wins")
                }
            } else if (listMax < tier) {
                notes.add("lists rate it lower; the phone's evidence wins")
            }
            if (tier == 1 && src.size < 2) {
                tier = 2
                notes.add("raised to YELLOW: only one list knows it, so it cannot be cross-checked")
            }
        } else if (fresh != null) {
            if (fresh.minTier > tier) tier = fresh.minTier
            notes.add("new in HyperOS 4, not in any list yet: ${Tier.of(tier).colour} from what it does")
        } else if (idx.loaded) {
            // Unknown to every list: the scan can say what depends on it, but not what it does.
            tier = 0
            notes.add("not in any list - unknown package, flagged and not touched")
        } else if (tier == 1) {
            tier = 2
            notes.add("raised to YELLOW: lists unavailable, so it cannot be confirmed as junk")
        }

        // Essential Google apps: never lower than their minimum, with plain advice.
        val ess = ESSENTIAL_GOOGLE[pkg.lowercase()]
        var note = ""
        if (ess != null) {
            var min = ess.minTier
            note = ess.note
            if (pkg.equals("com.android.chrome", true)) {
                note = when {
                    f.defaultBrowser -> { min = 2; "Chrome is your default browser. Set another browser as default first." }
                    facts.values.any { it.defaultBrowser } -> "You use another browser as default, so Chrome can be removed."
                    else -> "No default browser is set. Remove Chrome only if you have another browser."
                }
            }
            if (tier == 0 || tier < min) {
                tier = min
                notes.add("essential Google app: kept at ${Tier.of(tier).colour} or higher")
            }
        }

        // Green is split by how sure it is: Safe needs the phone and all three lists; otherwise Mostly okay.
        var final = Tier.of(tier)
        if (tier == 1) {
            val allThree = src.size >= 3 && src.values.all { it.tier == 1 }
            if (!(allThree && pv.tier == 1)) {
                final = Tier.MOSTLY
                notes.add("MOSTLY OK: " + if (pv.tier != 1) "the lists agree, but something small uses it" else "${src.size} of 3 lists agree")
            }
        }

        return Row(
            tier = final,
            risk = final.label,
            pkg = pkg,
            description = desc,
            phone = "${Tier.of(pv.tier).colour}: ${pv.why}",
            lists = lists,
            reason = notes.joinToString("; "),
            facts = f,
            userApp = pv.hasIcon || KEEP_UNTICKED.contains(pkg.lowercase()) || ess != null,
            category = category(pkg, desc, pv.hasIcon, f.partition),
            note = note,
            preTick = PRE_TICKED.contains(pkg.lowercase()) && tier in 1..2,
            scores = scores(pv.tier, src),
        )
    }

    private val installFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun installDate(text: String): LocalDateTime? = try {
        LocalDateTime.parse(text.trim(), installFormat).takeIf { it.year >= 2012 }
    } catch (e: Exception) {
        null
    }

    fun ordinaryRow(pkg: String, idx: ListIndex, facts: Map<String, PackageFacts>, setupTime: LocalDateTime?): Row {
        // Ordinary (non-system) apps, including junk the phone installs during first setup (games and the
        // like). They are never rated green or pre-ticked: the phone cannot tell setup junk from apps the
        // user restored from a backup at the same moment, so the user decides.
        val src = sources(pkg, idx)
        val desc = idx.describe(pkg)
        val f = facts[pkg.lowercase()]
        val whenText = if (f != null && f.installTime.isNotEmpty()) f.installTime else "unknown time"
        val by = if (f != null && f.installer.isNotEmpty() && !f.installer.equals("null", true)) f.installer else "no installer recorded"
        val d = f?.let { installDate(it.installTime) }
        val atSetup = d != null && setupTime != null && !d.isAfter(setupTime.plusHours(2))
        val cat = if (atSetup) "Installed during setup" else "Your apps"
        val reason = if (atSetup) "installed within 2 hours of the first app on this phone: probably preloaded at setup (apps restored from your backup arrive then too, so check it)"
        else "installed later, most likely by you"
        return Row(
            tier = Tier.APP, risk = Tier.APP.label, pkg = pkg, description = desc,
            phone = "ordinary app (not a system app), installed $whenText by $by", lists = listsSay(src), reason = reason,
            facts = f, userApp = true, category = cat, ordinary = true, atSetup = atSetup,
            preTick = PRE_TICKED.contains(pkg.lowercase()),
            // The phone's rating says only whether something else on it needs this app.
            scores = scores(if (f != null && f.seen) phoneVerdict(f, false).tier else 0, src),
        )
    }

    /** Locks the Play Store, Play services, and packages HyperDebloat needs while it runs (Android version only). */
    private fun lockIfNeeded(row: Row): Row {
        val k = row.pkg.lowercase()
        ALWAYS_KEEP[k]?.let { why ->
            return row.copy(tier = Tier.UNSAFE, risk = Tier.UNSAFE.label, locked = true, reason = row.reason + "; locked: $why")
        }
        val why = NEEDED_ON_PHONE[k] ?: return row
        return row.copy(
            tier = Tier.UNSAFE, risk = Tier.UNSAFE.label, locked = true,
            reason = row.reason + "; locked: HyperDebloat needs it while it runs on the phone ($why)",
        )
    }

    /**
     * Rates every installed package. [selfPackage] (HyperDebloat itself) is left out.
     * Packages already switched off or frozen are left out too; they are listed in Restore.
     */
    fun classify(idx: ListIndex, sets: Scanner.PackageSets, facts: Map<String, PackageFacts>, selfPackage: String): List<Row> {
        // The first ordinary app's install time marks when the phone was set up (system apps carry a build date).
        var setup: LocalDateTime? = null
        for (k in sets.all.keys) {
            if (sets.system.contains(k)) continue
            val f = facts[k] ?: continue
            val d = installDate(f.installTime) ?: continue
            if (setup == null || d.isBefore(setup)) setup = d
        }
        val rows = ArrayList<Row>()
        for ((k, pkg) in sets.all) {
            if (k == selfPackage.lowercase()) continue
            val f = facts[k]
            if (f != null && (f.userDisabled || f.userSuspended)) continue
            val row = if (sets.system.contains(k)) rating(pkg, true, idx, facts) else ordinaryRow(pkg, idx, facts, setup)
            if (row != null) rows.add(lockIfNeeded(row))
        }
        return rows.sortedWith(
            compareBy<Row> { it.tier.sortOrder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.category }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.pkg }
        )
    }

    /** "12 green, 30 yellow, ..." for the home screen. */
    fun summary(rows: List<Row>): String =
        listOf(Tier.SAFE, Tier.MOSTLY, Tier.MODERATE, Tier.HIGH, Tier.UNSAFE, Tier.FLAGGED, Tier.APP)
            .joinToString(", ") { t -> "${rows.count { it.tier == t }} ${t.colour.lowercase()}" }
}
