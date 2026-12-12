package com.overload.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * 0.28: the monthly crew showdown. Crew rankings go monthly instead of weekly, and whoever is on
 * top when the month ends is crowned champion for all of next month. The board, points and
 * champion all come from the same server the web app uses (crew.months, crew.champ); on a crew
 * whose server hasn't settled a month yet, the board still works from each phone's own points
 * and the champion banners simply don't show.
 */

private val GOLD28 = Color(0xFFD9B45F)

@Composable
fun CrownBadge(mo: String, modifier: Modifier = Modifier) = OvText("👑", 13, modifier = modifier.padding(start = 4.dp))

/** Is the monthly recap (Champion, Most improved, workouts, PRs, top post) due? Only once the server has settled last month. */
fun OverloadViewModel.monthlyRecapDue(): Boolean {
    if (!crew.on) return false
    val cs = crewState.value ?: return false
    if (LocalDate.now().dayOfMonth > 7) return false
    val pm = crew.prevMonthKey()
    return cs.crew.months.containsKey(pm) && data.value.settings.recapSeen != "${cs.crew.code}:$pm"
}

@Composable
fun MonthlyRecap(vm: OverloadViewModel, s: CrewState, c: Ctx) {
    if (!vm.monthlyRecapDue()) return
    val pm = vm.crew.prevMonthKey(); val v = s.crew.months[pm] ?: return
    val top = v.top; if (top.isEmpty()) return
    val pp = s.crew.months[vm.crew.prevMonthKey(pm)]
    val ppMap = pp?.top?.associate { it.id to it.mp } ?: emptyMap()
    val imp = top.map { it to (it.mp - (ppMap[it.id] ?: 0)) }.maxByOrNull { it.second }
    val days = top.sumOf { it.days }; val prs = top.sumOf { it.prs }
    val t0 = toD("$pm-01").atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val t1 = toD(vm.crew.monthKey()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val tp = s.posts.filter { it.ts in t0 until t1 && it.type == "workout" }.map { it to it.reacts.values.sumOf { a -> a.size } }.maxByOrNull { it.second }
    OvCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OvText("📊 ${vm.crew.monthName(pm)} in ${s.crew.name}", 15, FontWeight.Bold, modifier = Modifier.weight(1f))
            OvText("✕", 16, color = ov.mute, modifier = Modifier.clickable { vm.setSettings { it.copy(recapSeen = "${s.crew.code}:$pm") } }.padding(6.dp))
        }
        listOf("👑 Champion" to (top.firstOrNull()?.name ?: "–"), "📈 Most improved" to (if ((imp?.second ?: 0) > 0 && pp != null) imp!!.first.name else "–"),
            "🏋️ Workouts" to "$days", "🏆 PRs" to "$prs").chunked(2).forEach { row ->
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (k, v2) -> Column(Modifier.weight(1f).background(ov.soft, RoundedCornerShape(14.dp)).padding(10.dp)) { Sub(k); OvText(v2, 15, FontWeight.Bold) } }
            }
        }
        Row(Modifier.padding(top = 8.dp)) { Column(Modifier.weight(1f).background(ov.soft, RoundedCornerShape(14.dp)).padding(10.dp)) {
            Sub("⭐ Top post"); OvText(tp?.takeIf { it.second > 0 }?.let { "${vm.crew.member(it.first.by)?.name ?: "?"} · ${it.second} reacts" } ?: "–", 15, FontWeight.Bold)
        } }
    }
}

/** The Champion banner shown at the top of the Profile tab, or a crewmate's profile page, all next month. */
@Composable
fun ChampionBanner(vm: OverloadViewModel, s: CrewState, id: String) {
    val ch = s.crew.champ; if (ch == null || ch.id != id) return
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(GOLD28.copy(.18f), Color.Transparent))).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        OvText("👑", 24, modifier = Modifier.padding(end = 10.dp))
        Column { OvText("${vm.crew.monthName(ch.mo)} Champion", 16, FontWeight.Bold, GOLD28); Sub("Won the month in ${s.crew.name}") }
    }
}

// ============================ THE BOARD ============================
@Composable
fun MonthBoard(vm: OverloadViewModel, c: Ctx, s: CrewState, u: UiState) {
    val mo = vm.crew.monthKey(); val me = vm.myId(); val ch = vm.crew.champion()
    val rows = s.members.filter { it.profile != null }
        .map { m -> m to (vm.crew.moOf(m.profile, mo) ?: MonthStat(mo)) }
        .sortedWith(compareByDescending<Pair<Member, MonthStat>> { it.second.mp }.thenByDescending { it.second.days })
    val t = LocalDate.now(); val end = t.withDayOfMonth(t.lengthOfMonth()); val daysLeft = end.dayOfMonth - t.dayOfMonth + 1; val pct = (t.lengthOfMonth() - daysLeft + 1).toFloat() / t.lengthOfMonth()
    val lead = rows.firstOrNull()?.second?.mp ?: 0

    vm.crew.lastMonthFinal()?.let { (k, v) -> v.top.firstOrNull()?.let { champ ->
        OvCard(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(GOLD28.copy(.16f), Color.Transparent)), RoundedCornerShape(24.dp))) {
            Row(Modifier.fillMaxWidth().clickable { vm.openSheet(Sheet.MonthReveal(k)) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(GOLD28.copy(.18f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) { OvText("👑", 22) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Sub("${vm.crew.monthName(k).uppercase()} CHAMPION"); Title(champ.name, 18)
                    Sub("${champ.mp} pts" + (v.top.getOrNull(1)?.let { " · 2nd ${it.name}" } ?: "") + (v.top.getOrNull(2)?.let { " · 3rd ${it.name}" } ?: "")) }
                OvText("›", 20, FontWeight.Bold, ov.mute)
            }
        }
    } }

    OvCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Sub("THE ${vm.crew.monthName(mo).uppercase()} SHOWDOWN"); Title("Win the month", 20); Sub("Top of the board on the last day takes the crown.") }
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(64.dp)) {
                    val r = size.minDimension / 2 - 5
                    drawArc(Color.Gray.copy(.2f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5f, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
                    drawArc(GOLD28, -90f, 360f * pct, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5f, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) { OvText("$daysLeft", 18, FontWeight.Black); OvText(if (daysLeft == 1) "day left" else "days left", 9, FontWeight.Bold, ov.mute) }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrizeTile("👑", "Champion", "Crown and the title all next month, plus a gold cup", Modifier.weight(1.4f))
            PrizeTile("🥈", "2nd", "Silver cup", Modifier.weight(1f))
            PrizeTile("🥉", "3rd", "Bronze cup", Modifier.weight(1f))
        }
    }

    if (rows.isEmpty() || lead == 0) OvCard { Sub("No points yet this month. First workout takes the lead.") }
    else {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            listOf(1 to 2, 0 to 1, 2 to 3).forEach { (idx, place) -> val r = rows.getOrNull(idx)
                if (r == null || r.second.mp == 0) Spacer(Modifier.weight(1f)) else { val (m, z) = r
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(ov.card).clickable { vm.openSheet(Sheet.ProfilePage(m.id)) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (place == 1) OvText("👑", 18)
                        FramedEmblem(m.profile!!.rank.coerceIn(0, 7), m.profile.frame, m.profile.aura, Modifier.size(if (place == 1) 68.dp else 54.dp))
                        OvText(m.name, 14, FontWeight.Bold, align = TextAlign.Center); OvText("${z.mp} pts", 11, color = ov.mute, align = TextAlign.Center)
                        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(when (place) { 1 -> 40.dp; 2 -> 28.dp; else -> 20.dp })
                            .background(listOf(Color(0xFFE8B923), Color(0xFFB8C2CC), Color(0xFFC07A3E))[place - 1], RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { OvText("$place", 15, FontWeight.Black, Color.White) }
                    }
                }
            }
        }
        val mi = rows.indexOfFirst { it.first.id == me }
        if (mi > 0) { val gap = rows[mi - 1].second.mp - rows[mi].second.mp + 1
            OvCard { Row(verticalAlignment = Alignment.CenterVertically) { OvText("🎯", 16, modifier = Modifier.padding(end = 8.dp))
                OvText("$gap pts to pass ${rows[mi - 1].first.name} for ${if (mi == 1) "the crown" else ordinal28(mi)}. A workout with 30 sets is worth 40.", 14, modifier = Modifier.weight(1f)) } } }
        else if (mi == 0 && rows.size > 1 && rows[1].second.mp > 0) {
            OvCard { Row(verticalAlignment = Alignment.CenterVertically) { OvText("👑", 16, modifier = Modifier.padding(end = 8.dp))
                OvText("You lead by ${rows[0].second.mp - rows[1].second.mp} pts. ${rows[1].first.name} is next.", 14, modifier = Modifier.weight(1f)) } } }
        OvCard {
            rows.forEachIndexed { i, (m, z) -> val needsUpdate = m.profile?.mo == null && m.profile?.lmo == null
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.openSheet(Sheet.ProfilePage(m.id)) }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OvText("${i + 1}", 15, FontWeight.Black, ov.mute, Modifier.width(24.dp)); MemberAvatar(vm, m.id, m.name, 34); Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { OvText(m.name, 15, FontWeight.Bold); if (ch?.id == m.id) CrownBadge(ch.mo); if (m.ok) OvText(" ✓", 12, FontWeight.Black, Green) }
                    Bar(if (lead > 0) z.mp.toDouble() / lead else 0.0, GOLD28, Modifier.padding(vertical = 3.dp), 4)
                    if (needsUpdate) Sub("Needs the app update to count", color = GOLD28)
                    else Sub("${z.days} day${if (z.days == 1) "" else "s"} · ${z.sets} sets · ${z.prs} PR${if (z.prs == 1) "" else "s"}")
                }
                OvText(if (needsUpdate) "–" else "${z.mp}", 15, FontWeight.Black)
            } }
        }
    }
    MonthHow()
}

@Composable private fun PrizeTile(icon: String, label: String, desc: String, modifier: Modifier) =
    Column(modifier.background(ov.soft, RoundedCornerShape(14.dp)).padding(10.dp)) { OvText(icon, 16); OvText(label, 13, FontWeight.Bold, modifier = Modifier.padding(top = 2.dp)); Sub(desc) }

@Composable
private fun MonthHow() {
    var open by remember { mutableStateOf(false) }
    OvCard {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            OvText("How points work", 15, FontWeight.Bold, modifier = Modifier.weight(1f)); OvText(if (open) "︿" else "﹀", 14, color = ov.mute)
        }
        if (open) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HowTile("+10", "each day you train", Modifier.weight(1f)); HowTile("+1", "per set, up to 30 a day", Modifier.weight(1f))
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HowTile("+5", "per PR, up to 3 a day", Modifier.weight(1f)); HowTile("+15", "each week with 2+ workouts", Modifier.weight(1f))
            }
            Sub("Only one workout a day adds the day bonus, so splitting sessions doesn’t help. Points reset on the 1st. Synced phones are checked by the server (✓).", Modifier.padding(top = 10.dp))
        }
    }
}
@Composable private fun HowTile(v: String, l: String, modifier: Modifier) = Column(modifier.background(ov.soft, RoundedCornerShape(12.dp)).padding(10.dp)) { OvText(v, 18, FontWeight.Black, GOLD28); Sub(l) }
private fun ordinal28(n: Int) = "$n" + (if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" })

// ============================ MONTH POST (feed, final results) ============================
@Composable
fun MonthPostBody(vm: OverloadViewModel, p: Post) {
    val cs by vm.crewState.collectAsState()
    val mo = p.data.mo.ifEmpty { vm.crew.prevMonthKey() }
    val v = cs?.crew?.months?.get(mo)
    val top = v?.top ?: emptyList()
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().background(GOLD28.copy(.12f), RoundedCornerShape(16.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        OvText("👑", 22, modifier = Modifier.padding(end = 10.dp))
        Column { Sub("${vm.crew.monthName(mo).uppercase()} FINAL"); Title(top.firstOrNull()?.let { "${it.name} wins the month" } ?: "Month closed", 16)
            Sub("${v?.n ?: top.size} lifter${if ((v?.n ?: top.size) == 1) "" else "s"} scored") }
    }
    top.take(3).forEachIndexed { i, r -> Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        OvText(listOf("🥇", "🥈", "🥉")[i], 15, modifier = Modifier.padding(end = 6.dp))
        OvText(r.name, 14, modifier = Modifier.weight(1f)); Sub("${r.days} days · ${r.prs} PRs", Modifier.padding(end = 8.dp)); OvText("${r.mp}", 14, FontWeight.Bold)
    } }
    OvButton("See the podium", { vm.openSheet(Sheet.MonthReveal(mo)) }, Modifier.padding(top = 8.dp), small = true)
}

// ============================ MONTH-END REVEAL ============================
@Composable
fun MonthRevealSheet(vm: OverloadViewModel, mo: String) {
    val cs by vm.crewState.collectAsState(); val s = cs ?: return
    val v = s.crew.months[mo]
    if (v == null) { SheetHead("Month results") { vm.closeSheet() }; Sub("Results aren’t in yet."); return }
    val top = v.top; val me = vm.myId(); val mi = top.indexOfFirst { it.id == me }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Sub("${s.crew.name.uppercase()} · ${vm.crew.monthName(mo).uppercase()}")
        OvText(top.firstOrNull()?.let { "${it.name} takes the crown" } ?: "No champion this month", 24, FontWeight.Black, modifier = Modifier.padding(top = 4.dp).fillMaxWidth(), align = TextAlign.Center)
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            listOf(1 to 2, 0 to 1, 2 to 3).forEach { (idx, place) -> val r = top.getOrNull(idx)
                if (r == null) Spacer(Modifier.weight(1f)) else {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (place == 1) OvText("👑", 22)
                        MemberAvatar(vm, r.id, r.name, if (place == 1) 60 else 46)
                        OvText(r.name, 13, FontWeight.Bold, align = TextAlign.Center, modifier = Modifier.padding(top = 4.dp)); Sub("${r.mp} pts")
                        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(when (place) { 1 -> 70.dp; 2 -> 48.dp; else -> 34.dp })
                            .background(listOf(Color(0xFFE8B923), Color(0xFFB8C2CC), Color(0xFFC07A3E))[place - 1], RoundedCornerShape(10.dp, 10.dp, 4.dp, 4.dp)), contentAlignment = Alignment.Center) { OvText("$place", 18, FontWeight.Black, Color.White) }
                    }
                }
            }
        }
        OvText(when { mi == 0 -> "You won ${vm.crew.monthName(mo)}. Your crown and title are up all month, and a gold cup is in your trophy room."
            mi in 1..2 -> "You finished ${ordinal28(mi + 1)}. A ${if (mi == 1) "silver" else "bronze"} cup is in your trophy room."
            mi >= 3 -> "You finished ${ordinal28(mi + 1)} of ${v.n}. New month, new board."
            else -> "New month, new board. Every workout counts from the 1st." }, 13, color = ov.mute, modifier = Modifier.padding(top = 18.dp).fillMaxWidth(), align = TextAlign.Center)
        OvButton("Let’s go", { vm.closeSheet() }, Modifier.padding(top = 16.dp), bg = Red, fg = Color.White, wide = true)
    }
}

/** Checked when the Crew feed loads: shows the reveal once, with confetti for the winner. */
fun OverloadViewModel.monthRevealCheck() {
    if (ui.value.sheet != null) return
    val (k, v) = crew.lastMonthFinal() ?: return
    val key = "${crewState.value?.crew?.code}:$k"; if (data.value.settings.mrevSeen28 == key) return
    if (k != crew.prevMonthKey()) return
    setSettings { it.copy(mrevSeen28 = key) }
    openSheet(Sheet.MonthReveal(k)); haptic("success")
    if (v.top.firstOrNull()?.id == myId()) confetti(120)
}
