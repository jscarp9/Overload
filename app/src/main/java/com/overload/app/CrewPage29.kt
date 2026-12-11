package com.overload.app

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/*
 * 0.29: the Crew page, behind the gear on the slim crew head. Everything that used to crowd the
 * Arena chip row (Trophies, Records, Titles/rivals/awards, the weekly boss raid) plus Members,
 * invite and crew settings now live one tap deeper here, so Feed and Board stay clean.
 */

@Composable
fun CrewPageSheet(vm: OverloadViewModel, c: Ctx) {
    val cs by vm.crewState.collectAsState(); val s = cs ?: return
    val ctx = LocalContext.current
    val R = vm.crew.crewRankInfo(); val own = vm.crew.isOwner()
    SheetHead(s.crew.name) { vm.closeSheet() }
    OvCard {
        Row16("🛡", "Crew rank", if (R.nx != null) "${RANKS[R.r.coerceIn(0, 7)].name} · ${loc(R.nx - R.pts)} pts to ${RANKS[(R.r + 1).coerceIn(0, 7)].name}" else RANKS[R.r.coerceIn(0, 7)].name) { vm.closeSheet(); vm.openSheet(Sheet.RankUp("crew")) }
        Row16("🏆", "Trophies", "${s.crew.trophies.size} won") { vm.openSheet(Sheet.CrewSection("tro")) }
        Row16("📊", "Records", "Crew bests") { vm.openSheet(Sheet.CrewSection("rec")) }
        Row16("🎖", "Titles, rivals and awards", "") { vm.openSheet(Sheet.CrewSection("fun")) }
        Row16("⚔️", "Weekly boss raid", "") { vm.openSheet(Sheet.RaidInfo) }
    }
    OvCard {
        Row16("👥", "Members and invite", "${s.members.size} member${if (s.members.size == 1) "" else "s"}") { vm.openSheet(Sheet.CrewSettings) }
        Row16("📸", "Share crew card", "") { vm.closeSheet(); shareCrewCard(ctx, vm, s) }
        if (own) Row16("⚙", "Crew settings", "Name, banner, crest") { vm.openSheet(Sheet.CrewSettings) }
    }
}

@Composable
fun CrewSectionSheet(vm: OverloadViewModel, c: Ctx, sec: String) {
    val cs by vm.crewState.collectAsState(); val s = cs ?: return
    val title = when (sec) { "tro" -> "Trophies"; "rec" -> "Records"; else -> "Titles, rivals and awards" }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        OvButton("‹ Back", { vm.openSheet(Sheet.CrewPage) }, small = true)
        Title(title, 20, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        OvButton("Done", { vm.closeSheet() }, small = true, bg = Red, fg = Color.White)
    }
    when (sec) {
        "tro" -> { TrophyCase(vm, s); RaidWins(s); HallOfFame(vm, s) }
        "rec" -> { CrewRecords(vm, c); SeasonWall(vm, s, c) }
        else -> { TitlesRivalChallenge(vm, c); JokeAwards(vm, s) }
    }
}
