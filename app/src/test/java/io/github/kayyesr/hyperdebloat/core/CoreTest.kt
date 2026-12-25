package io.github.kayyesr.hyperdebloat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Canned phone output in the formats the PowerShell parsers were written against. */
class FakeShell(private val outputs: Map<String, String>) : Shell {
    val calls = ArrayList<String>()
    override fun stream(command: String, onLine: (String) -> Unit) {
        calls.add(command)
        (outputs[command] ?: "").split("\n").forEach(onLine)
    }
}

class CoreTest {

    private val dumpsys = """
Database versions:
  Internal:
Packages:
  Package [com.miui.analytics] (a1b2c3):
    userId=10101
    pkg=Package{d4 com.miui.analytics}
    codePath=/system/app/AnalyticsCore
    flags=[ SYSTEM HAS_CODE ALLOW_CLEAR_USER_DATA ]
    privateFlags=[ PRIVATE_FLAG_ACTIVITIES_RESIZE_MODE_RESIZEABLE ]
    signatures=PackageSignatures{e5 version:3, signatures:[abc123], past signatures:[]}
    firstInstallTime=2009-01-01 08:00:00
    installerPackageName=null
    User 0: ceDataInode=1 installed=true hidden=false suspended=false distractionFlags=0 stopped=false notLaunched=false enabled=0 instant=false virtual=false
  Package [android] (f6):
    userId=1000
    codePath=/system/framework/framework-res.apk
    flags=[ SYSTEM PERSISTENT ]
    signatures=PackageSignatures{a7 version:3, signatures:[platformsig], past signatures:[]}
    declared permissions:
      android.permission.FOO: prot=signature|privileged, INSTALLED
    User 0: installed=true hidden=false suspended=false enabled=0
  Package [com.miui.securitycenter] (g8):
    userId=1000
    sharedUser=SharedUserSetting{h9 android.uid.system/1000}
    codePath=/data/app/~~x/com.miui.securitycenter-1
    flags=[ SYSTEM UPDATED_SYSTEM_APP PERSISTENT ]
    privateFlags=[ PRIVILEGED ]
    signatures=PackageSignatures{i0 version:3, signatures:[platformsig], past signatures:[]}
    User 0: installed=true hidden=false suspended=false enabled=0
  Package [com.example.ownperm] (j1):
    userId=10200
    codePath=/product/app/OwnPerm
    flags=[ SYSTEM ]
    signatures=PackageSignatures{k2 version:3, signatures:[other], past signatures:[]}
    declared permissions:
      com.example.ownperm.permission.USE: prot=signature, INSTALLED
    User 0: installed=true hidden=false suspended=false enabled=0
  Package [com.mi.game.one] (l3):
    userId=10300
    codePath=/data/app/~~y/com.mi.game.one-1
    flags=[ HAS_CODE ]
    firstInstallTime=2026-10-20 10:00:00
    installerPackageName=com.xiaomi.mipicks
    install permissions:
      com.example.ownperm.permission.USE: granted=true
    User 0: installed=true hidden=false suspended=false enabled=0
  Package [com.user.app] (m4):
    userId=10301
    codePath=/data/app/~~z/com.user.app-1
    flags=[ HAS_CODE ]
    firstInstallTime=2026-10-22 18:30:00
    installerPackageName=com.android.vending
    User 0: installed=true hidden=false suspended=false enabled=0
  Package [com.frozen.one] (n5):
    userId=10302
    codePath=/system/app/Frozen
    flags=[ SYSTEM ]
    User 0: installed=true hidden=false suspended=true enabled=0
  Package [com.vendor.thing] (o6):
    userId=10303
    codePath=/vendor/app/Thing
    flags=[ SYSTEM ]
    User 0: installed=true hidden=false suspended=false enabled=0
Hidden system packages:
  Package [com.miui.securitycenter] (p7):
    userId=1000
    codePath=/system/priv-app/SecurityCenter
    flags=[ SYSTEM PERSISTENT ]
Queries:
  system apps queryable: false
""".trimIndent()

    private fun shell(extra: Map<String, String> = emptyMap()) = FakeShell(mapOf(
        "pm list packages --user 0" to listOf("android", "com.miui.analytics", "com.miui.securitycenter", "com.example.ownperm",
            "com.mi.game.one", "com.user.app", "com.frozen.one", "com.vendor.thing", "io.github.kayyesr.hyperdebloat", "com.android.settings")
            .joinToString("\n") { "package:$it" },
        "pm list packages -s --user 0" to listOf("android", "com.miui.analytics", "com.miui.securitycenter", "com.example.ownperm",
            "com.frozen.one", "com.vendor.thing", "com.android.settings").joinToString("\n") { "package:$it" },
        "dumpsys package packages" to dumpsys,
        "cmd package query-activities --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER" to
            "Activity #0:\n  priority=0\n  ActivityInfo:\n    name=com.user.app.Main\n    packageName=com.user.app\n",
        "dumpsys activity services" to """
  * ServiceRecord{q8 u0 com.example.ownperm/.Svc}
    app=ProcessRecord{r9 1234:com.example.ownperm/u0a200}
    Bindings:
      * IntentBindRec{s0}:
        * Client AppBindRecord{t1 ProcessRecord{u2 4321:com.user.app/u0a301}}
""".trimIndent(),
        "cmd role get-role-holders --user 0 android.app.role.HOME" to "com.miui.home",
        "ps -A -o NAME" to "NAME\ncom.miui.analytics\ncom.user.app:remote",
    ) + extra)

    @Test fun jsonRoundTrip() {
        val m = Json.parse("""{"a": "x\"y", "b": [1, 2.5, true, null], "c": {"d": "é"}}""").asMap()!!
        assertEquals("x\"y", m["a"])
        assertEquals(4, m["b"].asList()!!.size)
        assertEquals("é", m["c"].asMap()!!["d"])
        val s = Json.stringify(mapOf("com.a" to "2026-10-28 11:00:00", "b" to "suspended x"))
        assertEquals("suspended x", Json.parse(s).asMap()!!["b"])
    }

    @Test fun csvRoundTrip() {
        val text = Csv.write(listOf("Time", "Package", "Result"), listOf(listOf("2026-10-28T11:00:00", "com.a", "Failure [-1000], \"x\"")))
        val rows = Csv.read(text)
        assertEquals("Failure [-1000], \"x\"", rows[0]["Result"])
        assertEquals("com.a", rows[0]["Package"])
    }

    @Test fun partitions() {
        assertEquals("system_ext", Scanner.partition("/system_ext/priv-app/X"))
        assertEquals("vendor", Scanner.partition("/vendor/app/X"))
        assertEquals("mi_ext", Scanner.partition("/mi_ext/product/app/X"))
    }

    @Test fun factsAndRatings() {
        val sh = shell()
        val sc = Scanner(sh) {}
        val sets = sc.packageSets()
        val facts = sc.deviceFacts(sets.all)

        val sec = facts["com.miui.securitycenter"]!!
        assertTrue(sec.persistent)
        assertTrue(sec.privileged)
        assertEquals("system", sec.partition) // updated system app keeps its original partition
        assertTrue(sec.platformSigned)
        assertEquals(listOf("com.mi.game.one"), facts["com.example.ownperm"]!!.permHolders)
        assertEquals(listOf("com.user.app"), facts["com.example.ownperm"]!!.usedBy)
        assertTrue(facts["com.user.app"]!!.hasIcon)
        assertTrue(facts["com.frozen.one"]!!.userSuspended)
        assertTrue(facts["com.miui.analytics"]!!.running)

        val idx = ListIndex()
        idx.uad["com.miui.analytics"] = ListEntry(1, "Recommended", "Analytics")
        idx.fadeltd["com.miui.analytics"] = ListEntry(1, "safe", "Xiaomi analytics")
        idx.ovsky["com.miui.analytics"] = ListEntry(1, "phase1_safe", "")
        idx.uad["com.example.ownperm"] = ListEntry(1, "Recommended", "")
        idx.uad["com.vendor.thing"] = ListEntry(1, "Recommended", "")
        idx.fadeltd["com.vendor.thing"] = ListEntry(1, "safe", "")

        val rows = Classifier.classify(idx, sets, facts, "io.github.kayyesr.hyperdebloat")
        val by = rows.associateBy { it.pkg }

        assertFalse(by.containsKey("io.github.kayyesr.hyperdebloat")) // itself left out
        assertFalse(by.containsKey("com.frozen.one"))                // frozen: listed in Restore instead
        assertEquals(Tier.SAFE, by["com.miui.analytics"]!!.tier)
        assertEquals("Ads & tracking", by["com.miui.analytics"]!!.category)
        // persistent, but unknown to every list: flagged (as in the PowerShell version)
        assertEquals(Tier.FLAGGED, by["com.miui.securitycenter"]!!.tier)
        assertTrue(by["com.miui.securitycenter"]!!.phone.startsWith("RED: persistent"))
        assertEquals(Tier.FLAGGED, by["android"]!!.tier)
        // in use right now by another app -> ORANGE; one list says safe -> stays
        assertEquals(Tier.HIGH, by["com.example.ownperm"]!!.tier)
        // vendor partition -> yellow at least; two lists say safe but hardware stays yellow
        assertEquals(Tier.MODERATE, by["com.vendor.thing"]!!.tier)
        assertTrue(by["com.android.settings"]!!.locked)
        // ordinary apps: game installed within 2 h of the first app -> setup
        assertTrue(by["com.mi.game.one"]!!.atSetup)
        assertFalse(by["com.user.app"]!!.atSetup)
        assertEquals(Tier.APP, by["com.user.app"]!!.tier)
        // order: green first, blue last
        assertEquals(Tier.SAFE, rows.first().tier)
        assertEquals(Tier.APP, rows.last().tier)
    }

    @Test fun mostlyOkayAndEssentialGoogle() {
        val facts = HashMap<String, PackageFacts>()
        for (p in listOf("com.miui.analytics", "com.android.chrome", "com.google.android.gm", "com.android.vending"))
            facts[p] = PackageFacts().apply { seen = true; partition = "system" }
        val idx = ListIndex()
        for (p in facts.keys) {
            idx.uad[p] = ListEntry(1, "Recommended", "")
            idx.fadeltd[p] = ListEntry(1, "safe", "")
        }
        // Phone sees nothing using it, but only 2 of the 3 lists know it: Mostly okay, not Safe.
        assertEquals(Tier.MOSTLY, Classifier.rating("com.miui.analytics", true, idx, facts)!!.tier)
        idx.ovsky["com.miui.analytics"] = ListEntry(1, "phase1_safe", "")
        assertEquals(Tier.SAFE, Classifier.rating("com.miui.analytics", true, idx, facts)!!.tier)

        // Chrome as the default browser: kept at least yellow, with advice.
        facts["com.android.chrome"]!!.defaultBrowser = true
        val chrome = Classifier.rating("com.android.chrome", true, idx, facts)!!
        assertEquals(Tier.MODERATE, chrome.tier)
        assertTrue(chrome.note.contains("default browser"))
        assertEquals("Essential Google apps", chrome.category)
        // No default browser at all: careful advice, not "you use another browser".
        facts["com.android.chrome"]!!.defaultBrowser = false
        assertTrue(Classifier.rating("com.android.chrome", true, idx, facts)!!.note.contains("No default browser"))
        // Another browser is default: Chrome may be removed.
        facts["org.mozilla.firefox"] = PackageFacts().apply { seen = true; defaultBrowser = true }
        assertTrue(Classifier.rating("com.android.chrome", true, idx, facts)!!.note.contains("can be removed"))

        // Gmail: never ticked (userApp), advice to keep if used. Play Store: always unsafe.
        val gmail = Classifier.rating("com.google.android.gm", true, idx, facts)!!
        assertTrue(gmail.userApp)
        assertTrue(gmail.note.contains("don't use Gmail"))
        assertEquals(Tier.UNSAFE, Classifier.rating("com.android.vending", true, idx, facts)!!.tier)
    }

    @Test fun playStoreAndServicesAreLockedEvenInCustom() {
        val sets = Scanner.PackageSets(linkedMapOf("com.android.vending" to "com.android.vending", "com.google.android.gms" to "com.google.android.gms"),
            hashSetOf("com.android.vending", "com.google.android.gms"))
        val facts = HashMap<String, PackageFacts>()
        for (p in sets.all.keys) facts[p] = PackageFacts().apply { seen = true; partition = "product" }
        val idx = ListIndex().apply { for (p in sets.all.keys) { uad[p] = ListEntry(1, "Recommended", ""); fadeltd[p] = ListEntry(1, "safe", ""); ovsky[p] = ListEntry(1, "phase1_safe", "") } }
        val rows = Classifier.classify(idx, sets, facts, "io.github.kayyesr.hyperdebloat")
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.locked && it.tier == Tier.UNSAFE })
    }

    @Test fun categories() {
        assertEquals("Games", Classifier.category("com.xiaomi.glgm", "Xiaomi games centre", true, "product"))
        assertEquals("Media & music", Classifier.category("com.miui.player", "Music player", true, "product"))
        assertEquals("Ads & tracking", Classifier.category("com.miui.msa.global", "", false, "system"))
        assertEquals("Other preinstalled apps", Classifier.category("com.netflix.mediaclient", "", true, "product"))
        assertEquals("Essential Google apps", Classifier.category("com.google.android.youtube", "", true, "product"))
    }

    @Test fun unknownToListsIsFlagged() {
        val sh = shell()
        val sc = Scanner(sh) {}
        val sets = sc.packageSets()
        val facts = sc.deviceFacts(sets.all)
        val idx = ListIndex().apply { uad["something.else"] = ListEntry(1, "Recommended", "") }
        val row = Classifier.rating("com.miui.analytics", true, idx, facts)!!
        assertEquals(Tier.FLAGGED, row.tier)
        // no lists at all: green is raised to yellow
        val row2 = Classifier.rating("com.miui.analytics", true, ListIndex(), facts)!!
        assertEquals(Tier.MODERATE, row2.tier)
    }
}

class EngineTest {
    class MemStorage : Storage {
        val files = HashMap<String, String>()
        override fun readText(path: String) = files[path]
        override fun writeText(path: String, text: String, export: Boolean) { files[path] = text }
        override fun appendText(path: String, text: String) { files[path] = (files[path] ?: "") + text }
        override fun exists(path: String) = files.containsKey(path)
        override fun lastModified(path: String) = 0L
        override fun move(from: String, to: String) { files[to] = files.remove(from)!! }
        override fun delete(path: String) { files.remove(path) }
        override fun listDirs() = files.keys.filter { it.contains('/') }.map { it.substringBefore('/') }.distinct()
        override fun listFiles(dir: String) = files.keys.filter { it.startsWith("$dir/") }.map { it.substringAfter('/') }
    }

    @Test fun removeChecksThePhoneReallyDroppedIt() {
        val sh = FakeShell(mapOf(
            "pm uninstall -k --user 0 com.gone" to "Success",
            "pm list packages --user 0 com.gone" to "",
            "pm uninstall -k --user 0 com.sticky" to "Success",
            "pm list packages --user 0 com.sticky" to "package:com.sticky",
            "dumpsys package com.sticky" to "  User 0: ceDataInode=1 installed=true hidden=false suspended=true enabled=0",
            "pm uninstall -k --user 0 com.protected" to "Failure [-1000]",
            "pm list packages --user 0 com.protected" to "package:com.protected",
            "dumpsys package com.protected" to "  User 0: installed=true suspended=false",
            "pm suspend --user 0 com.protected" to "Error: not allowed",
        ))
        val e = Engine(sh, MemStorage(), {}, 35, "test").apply { deviceDir = "M_B" }
        assertEquals("Success", e.removeOnePackage("com.gone", false))
        assertTrue(e.removeOnePackage("com.sticky", false).startsWith("Suspended (could not be removed: Phone said Success"))
        assertEquals("Failure [-1000]", e.removeOnePackage("com.protected", false, noFreeze = true))
        assertTrue(e.removeOnePackage("com.protected", false).contains("freezing refused too: Error: not allowed"))
    }

    @Test fun removalIsLoggedAndRemembered() {
        val st = MemStorage()
        val e = Engine(FakeShell(emptyMap()), st, {}, 35, "test").apply { deviceDir = "M_B" }
        val results = listOf(
            Engine.Result("2026-10-28T11:00:00", "com.a", "SAFE", "Success", "desc a"),
            Engine.Result("2026-10-28T11:00:01", "com.b", "SAFE", "Suspended (came straight back after removal)", ""),
            Engine.Result("2026-10-28T11:00:02", "com.c", "SAFE", "Failure [-1000]", ""),
        )
        val s = e.finishRemoval(results)
        assertEquals(1, s.removed); assertEquals(1, s.frozen)
        val state = e.removedState()
        assertEquals("2026-10-28 11:00:00", state["com.a"])
        assertEquals("suspended 2026-10-28 11:00:01", state["com.b"])
        assertFalse(state.containsKey("com.c"))
        // Restore reads this log for dates and descriptions
        val items = e.restoreItems("M", Engine.PhoneState(mapOf("com.a" to true), emptySet(), emptySet())) { null }
        assertEquals("removed by HyperDebloat on 2026-10-28", items[0].reason)
        assertEquals("desc a", items[0].description)
    }

    @Test(expected = IllegalArgumentException::class)
    fun packageNamesAreCheckedBeforeShellUse() {
        Engine(FakeShell(emptyMap()), MemStorage(), {}, 35, "test").removeOnePackage("com.a; reboot", false)
    }
}

/** What changed for HyperOS 4 (Android 17) and the "Turn off ads" steps. */
class HyperOs4Test {
    private val lists = ListIndex().apply { uad["some.other"] = ListEntry(1, "Recommended", "") }
    private fun facts(vararg p: String) = HashMap<String, PackageFacts>().apply { for (x in p) put(x.lowercase(), PackageFacts().apply { seen = true; partition = "product" }) }

    /** "User 0" lines have extra fields in Android 17; a frozen app must still be recognised. */
    @Test fun readsAndroid17UserLine() {
        fun line(susp: Boolean) = "    User 0: ceDataInode=6465 deDataInode=4630 pccCeDataInode=0 pccDeDataInode=0 installed=true hidden=false " +
            "suspended=$susp appLockEnabled=false distractionFlags=0 stopped=false notLaunched=false enabled=0 instant=false virtual=false quarantined=false"
        fun engine(susp: Boolean) = Engine(FakeShell(mapOf("dumpsys package com.a" to line(susp))), EngineTest.MemStorage(), {}, 37, "test")
        assertTrue(engine(true).suspendedForUser("com.a"))
        assertFalse(engine(false).suspendedForUser("com.a"))
    }

    @Test fun newPackagesAreRatedAndDescribed() {
        val f = facts("com.xiaomi.ecc", "com.hyper.gallery.plugin", "com.unknown.thing")
        val ecc = Classifier.rating("com.xiaomi.ecc", true, lists, f)!!
        assertEquals(Tier.UNSAFE, ecc.tier)
        assertTrue(ecc.description.contains("emergency"))
        assertEquals(Tier.MODERATE, Classifier.rating("com.hyper.gallery.plugin", true, lists, f)!!.tier)
        assertEquals(Tier.FLAGGED, Classifier.rating("com.unknown.thing", true, lists, f)!!.tier)
        // Once a list knows the package, the lists decide as usual.
        lists.uad["com.hyper.gallery.plugin"] = ListEntry(4, "Unsafe", "")
        assertEquals(Tier.UNSAFE, Classifier.rating("com.hyper.gallery.plugin", true, lists, f)!!.tier)
    }

    @Test fun preTickedApps() {
        val f = facts("com.google.android.videos", "in.amazon.mShop.android.shopping", "com.user.app")
        f["com.google.android.videos"]!!.hasIcon = true
        for (m in listOf(lists.uad, lists.fadeltd)) m["com.google.android.videos"] = ListEntry(1, "safe", "")
        val tv = Classifier.rating("com.google.android.videos", true, lists, f)!!
        assertTrue(tv.preTick); assertTrue(tv.userApp) // still named in the confirmation
        // In use by something important on this phone: not ticked.
        f["com.google.android.videos"]!!.roles.add("current default home app")
        assertFalse(Classifier.rating("com.google.android.videos", true, lists, f)!!.preTick)
        assertTrue(Classifier.ordinaryRow("in.amazon.mShop.android.shopping", lists, f, null).preTick)
        assertFalse(Classifier.ordinaryRow("com.user.app", lists, f, null).preTick)
    }

    @Test fun everyRowCarriesThePhonesAndEachListsRating() {
        val f = facts("com.google.android.videos", "com.user.app", "com.unknown.thing")
        lists.uad["com.google.android.videos"] = ListEntry(1, "Recommended", "")
        lists.ovsky["com.google.android.videos"] = ListEntry(3, "phase3_risky", "")
        f["com.google.android.videos"]!!.usedBy.add("com.user.app")
        assertEquals(listOf(3, 1, 0, 3), Classifier.rating("com.google.android.videos", true, lists, f)!!.scores)
        assertEquals(listOf(1, 0, 0, 0), Classifier.rating("com.unknown.thing", true, lists, f)!!.scores)
        assertEquals(listOf(1, 0, 0, 0), Classifier.ordinaryRow("com.user.app", lists, f, null).scores)
    }

    @Test fun removalsAreRememberedAcrossASystemUpdate() {
        val st = EngineTest.MemStorage()
        st.files["M_OS3/removed_state.json"] = Json.stringify(mapOf("com.a" to "2026-11-01 10:00:00"))
        st.files["Other_OS3/removed_state.json"] = Json.stringify(mapOf("com.b" to "2026-11-01 10:00:00"))
        val e = Engine(FakeShell(emptyMap()), st, {}, 37, "test").apply { deviceDir = "M_OS4"; model = "M" }
        assertEquals(setOf("com.a"), e.removedState().keys)
        e.saveRemovedState(emptyMap()) // this build has its own record now, even if empty
        assertTrue(e.removedState().isEmpty())
    }

    @Test fun adStepsOnlyForWhatIsInstalled() {
        val all = AdGuide.steps { true }
        assertEquals(all.size, all.map { it.id }.distinct().size)
        assertTrue(all.all { it.targets.isNotEmpty() && it.doThis.isNotEmpty() && it.path.isNotEmpty() })
        assertEquals(listOf("personal", "usage"), AdGuide.steps { false }.map { it.id })
        assertFalse(AdGuide.steps { it != AdGuide.MSA }.any { it.id == "msa" })
    }
}

class MarkerLinesTest {
    private val m = "__HD_END_abc__"

    private fun run(chunks: List<String>): Pair<List<String>, Boolean> {
        val out = ArrayList<String>()
        val ml = MarkerLines(m)
        for (c in chunks) {
            val b = c.toByteArray(Charsets.UTF_8)
            if (ml.feed(b, b.size) { out.add(it) }) return out to true
        }
        return out to false
    }

    @Test fun stopsAtMarkerEvenWhenSplitAcrossReads() {
        val (lines, ended) = run(listOf("one\r\ntw", "o\nthree\n__HD_E", "ND_abc__\nignored\n"))
        assertTrue(ended)
        assertEquals(listOf("one", "two", "three"), lines)
    }

    @Test fun markerAfterLastLineWithoutLineBreak() {
        val (lines, ended) = run(listOf("Success", m + "\n"))
        assertTrue(ended)
        assertEquals(listOf("Success"), lines)
    }

    @Test fun missingMarkerIsNotAnEnd() {
        val (lines, ended) = run(listOf("a\nb\n"))
        assertFalse(ended)
        assertEquals(listOf("a", "b"), lines)
    }

    @Test fun multiByteCharacterSplitAcrossReads() {
        val bytes = "café\n$m\n".toByteArray(Charsets.UTF_8)
        val out = ArrayList<String>()
        val ml = MarkerLines(m)
        val cut = 4 // inside the two-byte é
        assertFalse(ml.feed(bytes.copyOfRange(0, cut), cut) { out.add(it) })
        val rest = bytes.copyOfRange(cut, bytes.size)
        assertTrue(ml.feed(rest, rest.size) { out.add(it) })
        assertEquals(listOf("café"), out)
    }
}

class ListGroupTest {
    private fun row(pkg: String, lists: String, scores: List<Int>, locked: Boolean = false) =
        Row(Tier.MODERATE, "", pkg, "", "", lists, "", scores = scores, locked = locked)

    @Test fun groupsByListAndRating() {
        val g = Classifier.listGroups(listOf(
            row("a", "UAD-ng: Recommended | fadeltd: safe", listOf(1, 1, 1, 0)),
            row("b", "UAD-ng: Recommended | ovsky: phase4_hidden", listOf(4, 1, 0, 3)),
            row("c", "UAD-ng: Unsafe | fadeltd: danger", listOf(4, 4, 4, 0)),
            row("d", "UAD-ng: Expert", listOf(1, 3, 0, 0)),
            row("e", "UAD-ng: Recommended", listOf(1, 1, 0, 0), locked = true),
            row("f", "not in any list", listOf(1, 0, 0, 0)),
        ))
        assertEquals(listOf("UAD-ng: Recommended", "UAD-ng: Expert", "fadeltd: Safe", "ovsky: Hidden"), g.map { it.name })
        assertEquals(setOf("a", "b"), g[0].pkgs)
    }
}

class ScanCacheTest {
    @Test fun savesAndLoadsForTheSamePhoneOnly() {
        val st = EngineTest.MemStorage()
        val rows = listOf(
            Row(Tier.MOSTLY, "MOSTLY OK", "com.miui.analytics", "Analytics \"quoted\"\nline", "green", "UAD", "why",
                userApp = false, category = "Ads & tracking", atSetup = true, note = "n", preTick = true, scores = listOf(1, 2, 0, 4)),
            Row(Tier.UNSAFE, "UNSAFE", "com.android.vending", "", "", "", "", userApp = true, locked = true),
        )
        ScanCache.save(st, "model|build", 1000L, "10:30", rows)
        val back = ScanCache.load(st, "model|build", now = 2000L)!!
        assertEquals("10:30", back.shownTime)
        assertEquals(rows, back.rows)
        assertNull(ScanCache.load(st, "other|build", now = 2000L))
        assertNull(ScanCache.load(st, "model|build", now = 1000L + ScanCache.MAX_AGE_MS + 1))
        ScanCache.clear(st)
        assertNull(ScanCache.load(st, "model|build", now = 2000L))
    }
}
