package com.overload.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Version shown to the user (CI sets it: 0.1, 0.2, ...). */
val VERSION: String = BuildConfig.VERSION_NAME

/**
 * Bump NEWS_ID whenever you change NEWS. The sheet pops up once on the next open for anyone whose
 * seenNews doesn't match. It's separate from VERSION because every push makes a new release, and
 * the sheet shouldn't pop up for releases with nothing new to say.
 */
const val NEWS_ID = 10
val NEWS = listOf(
    "Custom exercises stick" to "Add your own exercise once and it's saved. Next time it shows up under Your exercises when you search, with your last weight and reps.",
    "They light up the body map" to "Pick what a custom exercise works and it shows on your post-workout body map.",
    "Every workout hits the feed" to "Finish a workout and it goes straight to your crew feed. Your workouts from the last 2 months are in there too, at the day you did them.",
    "Selfies and captions" to "Want to add a photo or caption? Tap Add a caption or selfie after you finish, or the card at the top of the feed.",
    "A cleaner Crew" to "Crew is now three tabs: Feed, Board and Chat. Trophies, records, titles, rivals, awards and crew settings moved into the Crew page behind the gear.",
    "Tidier screens" to "Feed shows one card on top at most. Today and Stats have less on screen, with weekly quests and quest chains tucked into one Quests card.",
    "Smoother reordering" to "Drag the ≡ handle on any exercise in your plan and you'll feel a tick each time the drop spot changes, with a clear gap showing where it'll land.",
    "The monthly showdown" to "Crew rankings are now monthly. Earn points for every day you train, your sets, PRs and active weeks. Arena → Month shows the board and how many days are left.",
    "Win the month" to "The top lifter on the last day gets a crown and the Champion title for the whole next month, plus a gold cup. 2nd and 3rd get silver and bronze cups.",
    "Month-end reveal" to "On the 1st your crew sees the final podium. The weekly recap is now a monthly recap.",
    "Log time instead of reps" to "Stair master, treadmill, planks and other timed moves now log time. It switches on by itself for cardio and holds, or tap ⋯ on any exercise → Log time instead of reps. Type 1230 for 12 minutes 30 seconds.",
    "A real profile" to "Your Profile now shows your progress: rank and what it unlocks next, then vs now, your Big 3 total, strength levels, PRs, this month vs last, recent achievements and the badges you’re closest to.",
    "Profile settings" to "Customizing moved off the Profile. Tap the gear for plates, themes, pinned medals, bodyweight and which sections show.",
    "Coach on your profile" to "If Coach is on, you get a short note about your last 30 days once a month.",
    "Selfie posts" to "After a workout, tap Post to crew and add a selfie. Your stats go right on the photo. Only your crew sees it and it stays up for 6 months.",
    "Progress photos" to "Every selfie you post is also kept on your phone in Profile → Progress photos, so you can look back at your progress.",
    "Coach on your posts" to "If Coach wrote a recap for your workout, it shows on your crew post too.",
    "Meet Coach ✦" to "Tap the gold ✦ Coach button at the top and just ask: swap an exercise, short on time, deload week, change your split. Coach shows the change and you tap Apply. Your old plan goes to Trash first.",
    "Build your plan with AI" to "Snap a photo of your workout notes, type a list, or use your history, and AI builds your whole week. Plan → ⋯ → Build a whole new week with AI.",
    "Coach notes and form tips" to "A short recap after each workout, a coach note in your Monday report, and ✦ Form tips in each exercise’s ⋯ menu. AI is off until you allow it (Settings → Overload AI).",
    "Clean Plan page" to "One row per exercise. Tap it to edit, drag ≡ to reorder, swipe left to delete (with Undo), and tap the 🔗 between two exercises to make a superset.",
    "Rank up, explained" to "Tap the rank emblem at the top to see exactly what your next rank and your crew’s next rank need, plus every plate ranks unlock.",
    "Medals on your shelf" to "Pinned badges are minted coins in bronze, silver, gold and up. Tap your banner or plate on your profile to change them.",
    "Holiday Drops" to "Lift on a holiday and unlock a whole matching set: an animated plate with the year, a banner, a name effect, a crew reaction, a set burst and a dated medal. 3 crew lifts unlock a crew banner.",
    "New crew crests" to "Build your crest from a shape, pattern, emblem, metal, border and ribbon. It earns stars, wings, a crown and laurels as your crew ranks up.",
    "Faster logging" to "Hold a set’s number to copy it to the next set. Swipe a set left to remove it, with Undo. “Same as last time” fills your sets from your last session (⋯ menu).",
    "Crew" to "Stats sit inside the crew banner, the Arena has 4 tabs, Invite friends in crew settings, and Block or Report on any crew profile.",
    "Privacy" to "See what’s saved and shared in Settings → Help → Privacy."
)

@Composable
fun WhatsNewDialog(onClose: () -> Unit) =
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = ov.bg,
        confirmButton = { OvButton("Let's go 💪", onClose, bg = ov.ink, fg = ov.bg, wide = true) },
        title = { Title("What's new in $VERSION", 24) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Sub("Here's everything new in this update.")
                NEWS.forEach { (t, d) ->
                    Column(Modifier.padding(top = 12.dp)) {
                        OvText(t, 16, FontWeight.SemiBold)
                        OvText(d, 14, FontWeight.Medium, ov.mute)
                    }
                }
            }
        })
