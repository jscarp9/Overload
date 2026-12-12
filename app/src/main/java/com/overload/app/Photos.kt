package com.overload.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

/*
 * 0.26: selfie posts. A photo added to "Post to crew" is cropped to 4:5 and shrunk under
 * ~180 KB on the phone, then uploaded to the Overload server (crew/photo endpoint, shared with the
 * web app) so only crew members can see it. It stays on this phone in Progress photos even
 * after it leaves the crew feed (6 months, or sooner if removed).
 */

@Serializable data class PhotoEntry(val pid: String, val date: String, val day: String, val ts: Long, val exp: Long)

class PhotoService(private val vm: OverloadViewModel) {
    private val scope get() = vm.viewModelScope
    private val dir by lazy { File(vm.appContext.filesDir, "photos").apply { mkdirs() } }
    private val listFile by lazy { File(vm.appContext.filesDir, "overload-photos.json") }
    /** pid -> bytes once loaded, or "gone" if the server no longer has it. */
    val cache = MutableStateFlow<Map<String, Any>>(emptyMap())
    private val loading = HashSet<String>()

    fun list(): List<PhotoEntry> = runCatching { vm.jsonCodec.decodeFromString<List<PhotoEntry>>(listFile.readText()) }.getOrDefault(emptyList())
    private fun saveList(l: List<PhotoEntry>) = runCatching { listFile.writeText(vm.jsonCodec.encodeToString(l.takeLast(500))) }
    private fun file(pid: String) = File(dir, "$pid.jpg")
    private fun localBytes(pid: String): ByteArray? = file(pid).takeIf { it.exists() }?.readBytes()
    private fun putLocal(pid: String, b: ByteArray) = runCatching { file(pid).writeBytes(b) }

    fun record(pid: String, date: String, day: String, exp: Long) { saveList(list().filter { it.pid != pid } + PhotoEntry(pid, date, day, System.currentTimeMillis(), exp)) }
    private fun forget(pid: String) { saveList(list().filter { it.pid != pid }); file(pid).delete(); cache.update { it - pid } }

    /** Loads a photo's bytes: this phone's copy first, then the server. Fills [cache] when done. */
    fun get(pid: String) {
        if (pid.isEmpty() || cache.value.containsKey(pid) || pid in loading) return
        loading += pid
        scope.launch {
            val local = withContext(Dispatchers.IO) { localBytes(pid) }
            val b: Any = local ?: run {
                val r = vm.crew.call("photo/get", buildJsonObject { put("pid", pid) })
                val img = r["img"]?.jsonPrimitive?.contentOrNull
                if (img != null) { val d = Base64.decode(img, Base64.DEFAULT); withContext(Dispatchers.IO) { putLocal(pid, d) }; d } else "gone"
            }
            loading -= pid
            cache.update { it + (pid to b) }
        }
    }

    /** Centre-crops to 4:5 portrait and shrinks under ~180 KB (never over ~290 KB), the way it shows in the feed. */
    fun shrink(bmp0: Bitmap): ByteArray {
        val w0 = bmp0.width; val h0 = bmp0.height
        var sw = w0; var sh = h0
        if (w0.toFloat() / h0 > 0.8f) sw = (h0 * 0.8f).roundToInt() else sh = (w0 / 0.8f).roundToInt()
        sw = sw.coerceIn(1, w0); sh = sh.coerceIn(1, h0)
        val sx = ((w0 - sw) / 2).coerceIn(0, w0 - sw); val sy = ((h0 - sh) / 2).coerceIn(0, h0 - sh)
        val cropped = Bitmap.createBitmap(bmp0, sx, sy, sw, sh)
        var w = minOf(864, cropped.width); var q = 78; var bytes: ByteArray; var tries = 0
        while (true) {
            val h = (w / 0.8f).roundToInt()
            val scaled = if (w == cropped.width) cropped else Bitmap.createScaledBitmap(cropped, w, h, true)
            val out = ByteArrayOutputStream(); scaled.compress(Bitmap.CompressFormat.JPEG, q, out); bytes = out.toByteArray()
            if (bytes.size <= 180_000 || tries >= 12) break
            tries++; if (q > 56) q -= 8 else w = (w * 0.85f).roundToInt()
        }
        return bytes
    }
    /** EXIF-rotates to match how the photo actually looks, so sideways camera shots come out upright. */
    private fun exifRotation(cr: android.content.ContentResolver, u: Uri): Int = runCatching {
        val o = cr.openInputStream(u)!!.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL) }
        when (o) { android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90; android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180; android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0 }
    }.getOrDefault(0)
    fun shrinkUri(u: Uri): ByteArray? = runCatching {
        val cr = vm.appContext.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1; while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1600) sample *= 2
        var raw = cr.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
        val deg = exifRotation(cr, u)
        if (deg != 0) raw = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(deg.toFloat()) }, true)
        shrink(raw).takeIf { it.size <= 290_000 }
    }.getOrNull()

    fun upload(bytes: ByteArray, done: (PhotoRef?) -> Unit) = scope.launch {
        val r = vm.crew.call("photo/up", buildJsonObject { put("img", Base64.encodeToString(bytes, Base64.NO_WRAP)) })
        val pid = r["pid"]?.jsonPrimitive?.contentOrNull
        if (pid == null) {
            val e = r.err ?: ""
            vm.toast(if (e.contains("too", ignoreCase = true)) "That photo is too large. Try another one" else "Could not upload the photo. Check your connection")
            done(null); return@launch
        }
        val exp = r["exp"]?.jsonPrimitive?.longOrNull ?: (System.currentTimeMillis() + 183L * 86_400_000L)
        withContext(Dispatchers.IO) { putLocal(pid, bytes) }
        cache.update { it + (pid to bytes) }
        done(PhotoRef(pid, exp))
    }

    /** fromFeed: take it off the crew feed (goes to crew Trash for 30 days). Otherwise just forget it on this phone. */
    fun delete(pid: String, fromFeed: Boolean, done: (Boolean) -> Unit) = scope.launch {
        if (fromFeed) {
            val r = vm.crew.call("photo/del", buildJsonObject { put("pid", pid) })
            if (r.err != null) { done(false); return@launch }
            cache.update { it + (pid to "gone") }
        } else forget(pid)
        done(true)
    }

    fun saveToPhone(pid: String) {
        val b = (cache.value[pid] as? ByteArray) ?: localBytes(pid)
        if (b == null) { vm.toast("That photo is no longer available"); return }
        scope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val ctx = vm.appContext
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "overload-${pid.take(6)}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(b) }; true
            }.getOrDefault(false)
            withContext(Dispatchers.Main) { vm.toast(if (ok) "Saved to Photos" else "Could not save that photo") }
        }
    }
}

// ============================ UI ============================
@Composable
fun PhotoThumb(vm: OverloadViewModel, pid: String, modifier: Modifier = Modifier, big: Boolean = false, data: PostData? = null, onClick: (() -> Unit)? = null) {
    val cache by vm.photo.cache.collectAsState()
    LaunchedEffect(pid) { vm.photo.get(pid) }
    val v = cache[pid]
    Box(modifier.aspectRatio(4f / 5f).clip(RoundedCornerShape(if (big) 20.dp else 14.dp)).background(ov.soft).let { if (onClick != null) it.clickable(onClick = onClick) else it }) {
        if (v is ByteArray) {
            val bmp = remember(v) { BitmapFactory.decodeByteArray(v, 0, v.size).asImageBitmap() }
            Image(bmp, "Workout photo", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        if (data != null) PhotoStatsOverlay(data, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun PhotoStatsOverlay(d: PostData, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(.55f)).padding(horizontal = 8.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceAround) {
        StatPip(if (d.min > 0) "${d.min}" else "–", "min"); StatPip("${d.sets}", "sets"); StatPip(kfmt(d.vol), d.unit)
        if (d.prs > 0) StatPip("${d.prs}", "PR${if (d.prs > 1) "s" else ""}")
    }
}
@Composable private fun StatPip(v: String, l: String) = Row(verticalAlignment = Alignment.CenterVertically) { OvText(v, 15, FontWeight.Black, Color.White); OvText(" $l", 11, FontWeight.SemiBold, Color.White.copy(.75f)) }

/** "Progress photos" in the Profile tab: every selfie you've posted, kept on this phone. */
@Composable
fun PhotoLibrarySheet(vm: OverloadViewModel) {
    val list = remember { vm.photo.list().reversed() }
    SheetHead("Progress photos") { vm.closeSheet() }
    Sub("Every selfie you post is kept here on this phone, even after it leaves the crew feed.", Modifier.padding(bottom = 10.dp))
    if (list.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OvText("📸", 34); Title("No photos yet", 17); Sub("Finish a workout, tap Post to crew and add a selfie. It shows up here.")
        }
        return
    }
    list.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { e -> Column(Modifier.weight(1f).clickable { vm.openSheet(Sheet.PhotoView(null, e.pid)) }) {
                PhotoThumb(vm, e.pid, Modifier.fillMaxWidth()); Sub(e.date.takeLast(5).replace("-", "/"), Modifier.padding(top = 2.dp))
            } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A selfie post's photo, full size: save it, or take it off the feed / off this phone. */
@Composable
fun PhotoViewSheet(vm: OverloadViewModel, postId: String?, pid: String) {
    val cs by vm.crewState.collectAsState()
    val post = postId?.let { id -> cs?.posts?.firstOrNull { it.id == id } }
    val entry = remember(pid) { vm.photo.list().firstOrNull { it.pid == pid } }
    val me = vm.myId(); val own = cs?.crew?.owner == me
    val mine = post == null || post.by == me
    var confirm by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    SheetHead(if (post != null) (vm.crew.member2(post.by)?.name ?: "Former member") else "Progress photo", "Done") { vm.closeSheet() }
    PhotoThumb(vm, pid, Modifier.fillMaxWidth(), big = true, data = post?.data)
    val left = (post?.photo?.exp?.takeIf { it > 0 } ?: entry?.exp)?.let { exp -> ((exp - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0) }
    Sub((post?.data?.day?.ifEmpty { "Workout" } ?: entry?.day?.ifEmpty { "Workout" } ?: "Workout") + " · " + (post?.let { ago(it.ts) } ?: entry?.date ?: "") +
        (left?.let { " · in the feed $it more day${if (it == 1L) "" else "s"}" } ?: ""), Modifier.padding(top = 8.dp))
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OvButton("Save to phone", { vm.photo.saveToPhone(pid) }, small = true)
        if (post != null) { if (mine || own) OvButton("Remove from feed", { confirm = true }, small = true) }
        else OvButton("Delete from phone", { confirm = true }, small = true)
    }
    if (confirm) OvCard(Modifier.padding(top = 10.dp)) {
        Sub(if (post != null) "Take this photo off the crew feed? It goes to the crew Trash for 30 days, so you can bring it back." else "Delete this photo from this phone? If it is still in the crew feed it stays there.")
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OvButton("Keep it", { confirm = false }, small = true)
            OvButton(if (busy) "…" else if (post != null) "Remove" else "Delete", {
                if (!busy) { busy = true; vm.photo.delete(pid, fromFeed = post != null) { ok -> busy = false
                    if (ok) { vm.toast(if (post != null) "Photo moved to crew Trash for 30 days" else "Deleted from this phone"); vm.closeSheet() } else vm.toast("Could not remove it. Check your connection") } }
            }, small = true, fg = Red)
        }
    }
}
