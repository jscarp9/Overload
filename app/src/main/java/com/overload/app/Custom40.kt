package com.overload.app

/*
 * 0.31: typing your own exercise in Add exercise now saves it to your own list (Settings.cx), so
 * next time it shows up under "Your exercises" with your last weight and reps, and asks what
 * muscle it works so it lights up the body map. Reusing the same id keeps history and the
 * progress chart going. Customs you already logged before this existed are found from your plan
 * and history, so nothing has to be re-entered.
 */
val MUSCLES40 = MUSCLES.filter { it != "Other" }

private fun builtInIds(): Set<String> = LIB.map { slug(it.name) }.toSet()

/** Saved customs, plus any custom ids already in your plan or history that aren't saved yet. */
fun Ctx.customList(): List<CustomEx> {
    val builtIn = builtInIds(); val out = LinkedHashMap<String, CustomEx>()
    st.cx.forEach { out[it.id] = it }
    plan.flatMap { it.groups.flatten() }.forEach { e -> if (e.id !in builtIn && e.id !in out) out[e.id] = CustomEx(e.id, e.name, e.m, e.lo, e.hi) }
    d.sessions.values.forEach { s ->
        val ids = s.ex.keys + s.swap.values.map { it.id }
        ids.forEach { id -> if (id !in builtIn && id !in out && (s.ex[id] ?: emptyList()).any(::full)) out[id] = CustomEx(id, exName(id), exMuscle(id)) }
    }
    return out.values.filter { it.name.isNotBlank() }.sortedBy { it.name.lowercase() }
}

/** A unique slug for a brand-new custom, avoiding the library and anything already saved. */
fun Ctx.customNewId(name: String): String {
    val builtIn = builtInIds(); val base = slug(name).ifEmpty { "custom" }; val existing = customList()
    fun taken(id: String) = id in builtIn || existing.any { it.id == id && !it.name.equals(name, true) }
    var id = base; var n = 2
    while (taken(id)) id = "$base-${n++}"
    return id
}

/** Saves (or updates) a custom exercise, and backfills its muscle onto matching plan entries still stuck on Other. */
fun OverloadViewModel.saveCustomEx(c: CustomEx): CustomEx {
    val v = c.copy(ts = System.currentTimeMillis())
    setSettings { s -> val l = s.cx.toMutableList(); val i = l.indexOfFirst { it.id == v.id }; if (i >= 0) l[i] = v else l.add(v); s.copy(cx = l) }
    update { d -> d.copy(plan = d.plan?.map { day -> day.copy(groups = day.groups.map { g -> g.map { e -> if (e.id == v.id && (e.m.isEmpty() || e.m == "Other")) e.copy(m = v.m) else e } }) }) }
    return v
}
