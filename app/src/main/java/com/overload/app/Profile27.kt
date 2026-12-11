package com.overload.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * 0.27: the Profile becomes a real profile. Cards built from the same lift history, badges,
 * mastery and streak data the rest of the app already computes (Engine.kt), plus a few new
 * aggregations: then-vs-now, Big 3 total, this-month-vs-last and a 12-week heatmap.
 */

// ============================ DATA ============================
class LiftAcc(val k: String, val name: String) {
    var n = 0; var lastDate = ""
    var firstDate = ""; var firstW = 0.0; var firstR = 0; var firstE = 0.0
    var bestDate = ""; var bestW = 0.0; var bestR = 0; var bestE = 0.0
    val hist = mutableListOf<Pair<String, Double>>()
}
private val LEGCURL27 = Regex("leg curl|hamstring curl", RegexOption.IGNORE_CASE)

/** Best set per canonical lift (Engine's LIFTS), with the first-ever logged best and a history for sparklines. */
fun Ctx.liftHistory(): Map<String, LiftAcc> {
    val L = LinkedHashMap<String, LiftAcc>()
    rs.forEach { s -> s.ex.forEach { (id, a) ->
        val nm = exName(id)
        if (LEGCURL27.containsMatchIn(nm)) return@forEach
        val lf = LIFTS.firstOrNull { it.re.containsMatchIn(nm) } ?: return@forEach
        var best: SetEntry? = null
        a.forEach { x -> if (full(x) && (best == null || e1(x) > e1(best!!))) best = x }
        val b = best ?: return@forEach
        val acc = L.getOrPut(lf.k) {
            LiftAcc(lf.k, lf.name).also { it.firstDate = s.date; it.firstW = b.w!!; it.firstR = b.r!!; it.firstE = e1(b)
                it.bestDate = s.date; it.bestW = b.w!!; it.bestR = b.r!!; it.bestE = e1(b) }
        }
        if (acc.lastDate != s.date) { acc.n++; acc.lastDate = s.date }
        val v = e1(b)
        if (v > acc.bestE) { acc.bestDate = s.date; acc.bestW = b.w!!; acc.bestR = b.r!!; acc.bestE = v }
        acc.hist += s.date to v
    } }
    return L
}

data class ThenNow(val name: String, val firstW: Double, val firstR: Int, val firstDate: String, val bestW: Double, val bestR: Int, val gain: Int)
fun Ctx.thenVsNow(): List<ThenNow> = liftHistory().values.filter { it.n >= 2 }.sortedByDescending { it.n }.take(4)
    .map { ThenNow(it.name, it.firstW, it.firstR, it.firstDate, it.bestW, it.bestR, (it.bestE - it.firstE).roundToInt()) }

data class Big3(val total: Int, val perLift: List<Int>, val history: List<Int>, val missing: List<String>)
private val BIG3_KEYS = listOf("bench" to "Bench", "squat" to "Squat", "dead" to "Deadlift")
fun Ctx.big3(): Big3? {
    val L = liftHistory(); val per = BIG3_KEYS.map { (k) -> L[k]?.bestE?.roundToInt() ?: 0 }
    if (per.all { it == 0 }) return null
    val ends = (5 downTo 0).map { i -> if (i == 0) now else { val f = now.withDayOfMonth(1).plusMonths((-i).toLong()); f.withDayOfMonth(f.lengthOfMonth()) } }
    val hist = ends.map { end -> val endIso = iso(end); BIG3_KEYS.sumOf { (k) -> L[k]?.hist?.filter { it.first <= endIso }?.maxOfOrNull { it.second } ?: 0.0 }.roundToInt() }
    val missing = BIG3_KEYS.filterIndexed { i, _ -> per[i] == 0 }.map { it.second }
    return Big3(per.sum(), per, hist, missing)
}

data class MonthAgg(val workouts: Int, val sets: Int, val vol: Double, val prs: Int)
fun Ctx.monthAgg(a: String, b: String): MonthAgg {
    val ss = rs.filter { it.date in a..b }
    return MonthAgg(ss.map { it.date }.distinct().size, ss.sumOf(::sSets), ss.sumOf(::sVol), ss.sumOf { stats(it).prs.size })
}
data class MonthCmp(val labelA: String, val labelB: String, val days: Int, val a: MonthAgg, val b: MonthAgg)
fun Ctx.monthCompare(): MonthCmp {
    val td = now; val dd = td.dayOfMonth; val moStart = td.withDayOfMonth(1)
    val pm = moStart.minusMonths(1); val pmTo = pm.withDayOfMonth(min(dd, pm.lengthOfMonth()))
    return MonthCmp(MON[td.monthValue - 1], MON[pm.monthValue - 1], dd, monthAgg(iso(moStart), iso(td)), monthAgg(iso(pm), iso(pmTo)))
}

data class Achievement(val date: String, val icon: String, val title: String, val sub: String)
fun Ctx.recentAchievements(): List<Achievement> {
    val out = mutableListOf<Achievement>(); val lim = iso(now.minusDays(75))
    eng.R.forEach { r -> r.list.forEach { d -> if (d >= lim) out += Achievement(d, r.icon, r.name, "Weekly badge") } }
    rs.filter { it.date >= lim }.forEach { s -> stats(s).prs.take(2).forEach { id ->
        (s.ex[id] ?: emptyList()).filter(::full).maxByOrNull(::e1)?.let { b -> out += Achievement(s.date, "🏆", "${exName(id)} PR", "${fmtN(b.w!!)} × ${b.r}") } } }
    st.goals.forEach { g -> if (g.doneAt != null && g.doneAt >= lim) out += Achievement(g.doneAt, "🎯", "Goal hit: ${exName(g.ex)} ${fmtN(g.w)}", "") }
    return out.sortedByDescending { it.date }.take(6)
}
fun Ctx.nearBadges(): List<Bdg> = eng.B.filter { !it.earned && !it.hid && it.tgt > 0 && it.cur > 0 }.sortedByDescending { it.cur / it.tgt }.take(3)

/** 84 days (12 weeks), oldest first; -1 = future, else sets logged that day. */
fun Ctx.heatmap(): List<Int> {
    val sets = HashMap<String, Int>(); rs.forEach { s -> sets[s.date] = (sets[s.date] ?: 0) + sSets(s) }
    val start = weekDates(now)[0].minusWeeks(11); val td = iso(now)
    return (0 until 84).map { i -> val d = iso(start.plusDays(i.toLong())); if (d > td) -1 else (sets[d] ?: 0) }
}
fun fd27(d: String?): String { if (d.isNullOrEmpty()) return ""; val t = toD(d); return "${MON[t.monthValue - 1]} ${t.dayOfMonth}" }

// ============================ CARDS ============================
private val GOLD = Color(0xFFD9B45F)
@Composable private fun S28Card(title: String, see: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = OvCard {
    if (title.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) { OvText(title, 16, FontWeight.Bold, modifier = Modifier.weight(1f)); see?.invoke() }
    Column(Modifier.padding(top = if (title.isNotEmpty()) 8.dp else 0.dp), content = content)
}
@Composable private fun SeeAll(onClick: () -> Unit) = OvText("See all ›", 13, FontWeight.SemiBold, GOLD, Modifier.clickable(onClick = onClick))

@Composable
fun RankCard(vm: OverloadViewModel, c: Ctx) {
    val e = c.eng; val nx = RANKS.getOrNull(e.rank + 1); val un = nx?.let { UNLOCKS[e.rank + 1] }
    var pct = 1.0; var step = "You’re at the top rank. Prestige keeps going."
    val t = e.trial
    if (t != null) { pct = min(1.0, (t.days.toDouble() / max(1, t.need) + t.beat.toDouble() / max(1, t.needBeat)) / 2)
        step = "Promotion trial is on: train your planned days and beat last week on ${t.needBeat} lifts to reach ${RANKS[t.tier].name}." }
    else if (nx != null) { val a = min(1.0, e.active.toDouble() / nx.weeks); val b = min(1.0, e.bcount.toDouble() / nx.badges); pct = (a + b) / 2
        val wk = max(0, nx.weeks - e.active); val bd = max(0, nx.badges - e.bcount)
        step = if (wk > 0 && bd > 0) "$wk more active week${if (wk > 1) "s" else ""} and $bd more badge${if (bd > 1) "s" else ""} to start your ${nx.name} trial."
        else if (wk > 0) "$wk more active week${if (wk > 1) "s" else ""} to start your ${nx.name} trial. Train 2+ times this week."
        else if (bd > 0) "$bd more badge${if (bd > 1) "s" else ""} to start your ${nx.name} trial."
        else "Ready for your ${nx.name} trial. It starts on your next planned day." }
    val col = Color(if (nx != null) nx.light else RANKS[e.rank].light)
    OvCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(84.dp).clickable { vm.openSheet(Sheet.RankUp("you")) }) {
                    val r = size.minDimension / 2 - 6
                    drawArc(Color.Gray.copy(.18f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(6f, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
                    drawArc(col, -90f, (360 * pct).toFloat(), false, style = androidx.compose.ui.graphics.drawscope.Stroke(6f, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
                }
                FramedEmblem(e.rank, c.st.frame, c.st.aura, Modifier.size(56.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Sub("YOUR RANK"); Title(e.rname, 24)
                Sub((if (nx != null) "${(pct * 100).roundToInt()}% of the way to ${nx.name}" else "Top rank") + " · ${e.power} rank power")
            }
        }
        Row(Modifier.padding(top = 12.dp)) { OvText("🎯", 15, modifier = Modifier.padding(end = 8.dp, top = 1.dp)); OvText(step, 14, modifier = Modifier.weight(1f)) }
        if (un != null) Row(Modifier.padding(top = 10.dp).fillMaxWidth().background(GOLD.copy(.12f), RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OvText("🎁", 16, modifier = Modifier.padding(end = 8.dp)); OvText("${nx!!.name} unlocks ", 14, modifier = Modifier.weight(1f, false))
            OvText(un, 13, FontWeight.Bold)
        }
        if (c.feat("season")) { val xp = e.xp % 200
            Row(Modifier.padding(top = 12.dp)) { Sub("Season level ${e.lvl}", Modifier.weight(1f)); OvText(if (e.lvl >= 30) "Maxed" else "${200 - xp} XP to ${e.lvl + 1}", 13, FontWeight.Bold) }
            Bar(if (e.lvl >= 30) 1.0 else xp / 200.0, GOLD, Modifier.padding(top = 4.dp))
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OvButton("Rank ladder", { vm.openSheet(Sheet.Psec("ladder")) }, Modifier.weight(1f), small = true)
            if (c.feat("season")) OvButton("Season pass", { vm.openSheet(Sheet.Pass) }, Modifier.weight(1f), small = true)
        }
    }
}

@Composable
fun HighlightsCard(c: Ctx) {
    val e = c.eng; val fav = c.liftHistory().values.maxByOrNull { it.n }?.name ?: ""
    OvCard {
        Row(Modifier.fillMaxWidth()) {
            listOf(e.workouts.toString() to "Workouts", lifeFmt(e.lifeVol) to "${c.unit} moved", e.lifePR.toString() to "PRs").forEach { (v, l) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Title(v, 19); Sub(l, align = TextAlign.Center) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            listOf("${e.best} wk" to "Best streak", fav.ifEmpty { "–" } to "Favorite lift", (e.since?.let { "${MON[toD(it).monthValue - 1]} ’${it.take(4).takeLast(2)}" } ?: "–") to "Lifting since").forEach { (v, l) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Title(v, 15); Sub(l, align = TextAlign.Center) } }
        }
    }
}

@Composable
fun CoachNoteCard(vm: OverloadViewModel, c: Ctx) {
    vm.ai.store.collectAsState().value; vm.ai.tick.collectAsState().value
    val note = vm.ai.monthlyNote(c) ?: return
    OvCard { Row { OvText("✦", 16, modifier = Modifier.padding(end = 10.dp, top = 1.dp))
        Column { OvText("Coach · ${MON[LocalDate.now().monthValue - 1]}", 12, FontWeight.ExtraBold, GOLD)
            OvText(if (note.isEmpty()) "writing…" else note, 14, color = if (note.isEmpty()) ov.mute else ov.ink, modifier = Modifier.padding(top = 3.dp)) } } }
}

@Composable
fun ActiveGoalCard(vm: OverloadViewModel, c: Ctx) {
    if (!c.feat("goals")) return
    val g = c.st.goals.firstOrNull { it.doneAt == null } ?: return
    val info = runCatching { c.goalInfo(g) }.getOrNull() ?: return
    OvCard {
        Row(verticalAlignment = Alignment.CenterVertically) { OvText("${c.exName(g.ex)} ${fmtN(g.w)} ${c.unit}", 15, FontWeight.Bold, modifier = Modifier.weight(1f)); OvText("${info.pct}%", 15, FontWeight.Black, GOLD) }
        Bar(info.pct / 100.0, GOLD, Modifier.padding(top = 6.dp))
        Sub(when (info.status) { "on" -> "On pace · projected ${fd27(info.proj)}"; "behind" -> "Behind pace · projected ${fd27(info.proj)}, target ${fd27(g.date)}"; else -> "Keep logging this lift to get a projection" }, Modifier.padding(top = 4.dp))
    }
}

@Composable
fun ThenNowCard(c: Ctx) {
    val list = c.thenVsNow(); if (list.isEmpty()) return
    S28Card("Then vs now") {
        list.forEach { x -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { OvText(x.name, 15, FontWeight.SemiBold); Sub("since ${fd27(x.firstDate)}") }
            OvText("${fmtN(x.firstW)}×${x.firstR}", 14, color = ov.mute)
            OvText(" → ", 13, color = GOLD); OvText("${fmtN(x.bestW)}×${x.bestR}", 15, FontWeight.Bold)
            if (x.gain > 0) OvText(" +${x.gain} ${c.unit}", 13, FontWeight.Bold, Color(0xFF3BB273))
        } }
        Sub("Change in estimated 1-rep max since your first logged session.", Modifier.padding(top = 4.dp))
    }
}

@Composable
fun Big3Card(c: Ctx) {
    val b = c.big3() ?: run { S28Card("Big 3 total") { Sub("Log bench press, squat and deadlift to see your total and watch it climb.") }; return }
    val prev = b.history.getOrElse(b.history.size - 2) { 0 }; val gain = b.history.last() - prev
    S28Card("Big 3 total") {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) { Title("${b.total} ${c.unit}", 30); Sub("estimated"); if (gain > 0 && prev > 0) OvText("+$gain this month", 12, FontWeight.Bold, Color(0xFF3BB273)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Bench", "Squat", "Deadlift").forEachIndexed { i, n -> Column(Modifier.weight(1f).background(ov.soft, RoundedCornerShape(12.dp)).padding(8.dp)) {
                Sub(n); OvText(if (b.perLift[i] > 0) "${b.perLift[i]}" else "–", 16, FontWeight.Bold) } }
        }
        if (b.missing.isNotEmpty()) Sub("Log ${b.missing.joinToString(" and ").lowercase()} to complete your total.", Modifier.padding(top = 6.dp))
    }
}

@Composable
fun StrengthLevelsCard(vm: OverloadViewModel, c: Ctx) {
    val list = c.liftRanks().sortedByDescending { it.e }.take(5)
    if (list.isEmpty()) { if (c.st.bw <= 0) S28Card("Strength levels") { Sub("Add your bodyweight to see how strong each lift is for your size.")
        OvButton("Add bodyweight", { vm.openSheet(Sheet.ProfileSettings) }, Modifier.padding(top = 8.dp), small = true) }; return }
    S28Card("Strength levels", { SeeAll { vm.openSheet(Sheet.Psec("lr")) } }) {
        list.forEach { x -> val col = if (x.t > 0) Color(TIERS[x.t - 1].second) else ov.mute; val nx = TIERS.getOrNull(x.t)
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) { OvText(x.name, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f)); OvText(if (x.t > 0) TIERS[x.t - 1].first else "Unranked", 13, FontWeight.Bold, col) }
            Bar(max(.04, min(1.0, if (x.t >= TIERS.size) 1.0 else (x.t.toDouble() / TIERS.size))), col, Modifier.padding(bottom = 2.dp))
            Sub(if (nx != null && x.nextW > 0) "${x.nextW} ${c.unit} to ${nx.first}" else "Top level")
        }
    }
}

@Composable
fun PrsCard(c: Ctx) {
    val list = c.liftHistory().values.sortedByDescending { it.bestE }.take(5); if (list.isEmpty()) return
    S28Card("Personal records") { list.forEach { x -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OvText(x.name, 15, modifier = Modifier.weight(1f)); OvText("${fmtN(x.bestW)} × ${x.bestR}", 15, FontWeight.Bold); Sub(fd27(x.bestDate), Modifier.padding(start = 8.dp)) } } }
}

@Composable
fun MonthCard(c: Ctx) {
    val m = c.monthCompare()
    S28Card("${m.labelA} vs ${m.labelB}") {
        val rows = listOf(Triple("Workouts", m.a.workouts, m.b.workouts), Triple("Sets", m.a.sets, m.b.sets), Triple("PRs", m.a.prs, m.b.prs))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { (l, a, b) -> val d = a - b
                Column(Modifier.weight(1f).background(ov.soft, RoundedCornerShape(12.dp)).padding(8.dp)) {
                    Sub(l); OvText("$a", 17, FontWeight.Bold)
                    OvText((if (d > 0) "▲ $d" else if (d < 0) "▼ ${-d}" else "="), 12, FontWeight.Bold, if (d > 0) Color(0xFF3BB273) else if (d < 0) Color(0xFFE25A62) else ov.mute) } }
        }
        Sub("First ${m.days} days of each month, so it’s a fair race.", Modifier.padding(top = 8.dp))
    }
}

@Composable
fun RecentCard(vm: OverloadViewModel, c: Ctx) {
    val list = c.recentAchievements(); if (list.isEmpty()) return
    S28Card("Recent achievements", { SeeAll { vm.openSheet(Sheet.Badges16("mile")) } }) {
        list.forEach { x -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(GOLD.copy(.14f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { OvText(x.icon, 18) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) { OvText(x.title, 15, FontWeight.SemiBold); if (x.sub.isNotEmpty()) Sub(x.sub) }
            Sub(fd27(x.date))
        } }
    }
}

@Composable
fun NearBadgesCard(vm: OverloadViewModel, c: Ctx) {
    val list = c.nearBadges(); if (list.isEmpty()) return
    S28Card("Almost there") { list.forEach { b -> val pct = (b.cur / b.tgt * 100).roundToInt()
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { vm.openSheet(Sheet.BadgeInfo(b.k)) }) {
            Box(Modifier.size(38.dp).background(ov.soft, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { OvText(b.icon, 18) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Row { OvText(b.name, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f)); OvText("${loc(b.cur)}/${loc(b.tgt)}", 13, FontWeight.Bold) }
                Bar(pct / 100.0, GOLD, Modifier.padding(top = 4.dp)); if (b.desc.isNotEmpty()) Sub(b.desc)
            }
        }
    } }
}

@Composable
fun HeatmapCard(c: Ctx) {
    val heat = c.heatmap(); val n = heat.count { it > 0 }
    S28Card("Consistency") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            heat.chunked(7).forEach { col -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                col.forEach { v -> Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(2.dp)).background(
                    when { v < 0 -> Color.Transparent; v == 0 -> ov.soft; v < 10 -> GOLD.copy(.35f); v < 20 -> GOLD.copy(.65f); else -> GOLD }
                )) }
            } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Sub("$n training day${if (n == 1) "" else "s"} in the last 12 weeks", Modifier.weight(1f))
        }
    }
}

@Composable
fun MuscleMapCard(vm: OverloadViewModel, c: Ctx) {
    val mastery = c.mastery(); if (mastery.isEmpty()) return
    val colors = HashMap<String, Color>(); mastery.forEach { m -> if (m.t > 0) MKEY[m.k]?.forEach { region -> colors[region] = Color(TIERS[m.t - 1].second) } }
    S28Card("Muscle map", { SeeAll { vm.openSheet(Sheet.Psec("mast")) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1.1f)) { BodyMap(emptyMap(), colors = colors, legend = false) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) { mastery.take(5).forEach { m -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Sub(m.k, Modifier.weight(1f)); OvText(if (m.t > 0) TIERS[m.t - 1].first else "–", 12, FontWeight.Bold, if (m.t > 0) Color(TIERS[m.t - 1].second) else ov.mute) } } }
        }
    }
}

// ============================ PROFILE SETTINGS ============================
val SECS28 = listOf(
    "rank" to "Rank progress", "high" to "Highlights", "coach" to "Coach note (only you)", "goal" to "Active goal",
    "then" to "Then vs now", "big3" to "Big 3 total", "lvl" to "Strength levels", "prs" to "Personal records",
    "month" to "This month vs last", "recent" to "Recent achievements", "near" to "Almost there", "heat" to "Consistency",
    "mus" to "Muscle map", "tro" to "Trophies", "photos" to "Progress photos (only you)"
)

@Composable
fun ProfileSettingsSheet(vm: OverloadViewModel, c: Ctx) {
    val bl = c.boxesLeft().size
    SheetHead("Profile settings") { vm.closeSheet() }
    OvCard {
        Row16("✎", "Name, motto and details", "Edit") { vm.openSheet(Sheet.ProfEdit(null)) }
        Row16("📌", "Pinned medals", "Pick 3") { vm.openSheet(Sheet.PinPick) }
        Row16(if (bl > 0) "🎁" else "🎨", "Customize", if (bl > 0) "$bl mystery box${if (bl > 1) "es" else ""}" else "Plates, themes, effects, sounds") { vm.openSheet(Sheet.Locker(null)) }
        if (c.cs != null) Row16("👀", "Preview as crew", "What your crew sees") { vm.openSheet(Sheet.ProfilePage(c.myId ?: "")) }
    }
    Lbl("BODYWEIGHT")
    OvCard {
        var bw by remember { mutableStateOf(if (c.st.bw > 0) fmtN(c.st.bw) else "") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumBox(bw, "Your bodyweight", { v -> bw = v; vm.setSettings { s -> s.copy(bw = v.toDoubleOrNull() ?: 0.0) } }, Modifier.weight(1f))
            Sub(" ${c.unit}", Modifier.padding(start = 6.dp))
        }
        Sub("Used for strength levels and lift ranks.", Modifier.padding(top = 8.dp))
    }
    Lbl("SHOW ON YOUR PROFILE")
    OvCard {
        SECS28.forEach { (k, l) -> TogRowPub(l, null, c.st.hide28[k] != true) { on ->
            vm.setSettings { s -> s.copy(hide28 = if (on) s.hide28 - k else s.hide28 + (k to true)) }; vm.crew.sync(true)
        } }
    }
    Lbl("MORE")
    OvCard {
        Row16("🏅", "Badges", "${c.eng.B.count { it.earned }} earned") { vm.openSheet(Sheet.Badges16("mile")) }
        Row16("🏆", "Trophy room", "") { vm.openSheet(Sheet.TrophyRoom(null)) }
        if (c.feat("season")) Row16("🎟", "Season pass", "Level ${c.eng.lvl} of 30") { vm.openSheet(Sheet.Pass) }
        Row16("🪜", "Rank ladder", "") { vm.openSheet(Sheet.Psec("ladder")) }
        Row16("📈", "Lifetime stats", "") { vm.openSheet(Sheet.Psec("life")) }
        Row16("🎬", "${LocalDate.now().year} Year in review", if (LocalDate.now().monthValue == 12) "Ready" else "Preview") { vm.openYear(true) }
    }
}

@Composable
fun TrophiesStripCard(vm: OverloadViewModel, c: Ctx) {
    val list = c.trophies(); val got = list.filter { it.earned }
    S28Card("Trophies", { Sub("${got.size}/${list.size}") }) {
        if (got.isEmpty()) Sub("Your first trophy comes at Bronze.")
        else Row(Modifier.horizontalScrollC(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            got.take(12).forEach { t -> Box(Modifier.size(54.dp).background(ov.soft, RoundedCornerShape(14.dp)).clickable { vm.openSheet(Sheet.TrophyInfo(t.k, true)) }, contentAlignment = Alignment.Center) { TrophyView(t, Modifier.size(44.dp)) } }
        }
    }
}
