package com.triposr.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Project(
    val id: String,
    val name: String,
    val created: Long,
    val backend: String,
    val quality: String,
    val seconds: Double,
    val vertices: Int,
    val triangles: Int,
    /** Seconds per pipeline stage (Stage names), for the result screen and diagnostics. */
    val timings: Map<String, Double> = emptyMap(),
    /** TRIPOSR, TRIPOSG or a Creations.Kind name; inferred for projects saved before it existed. */
    val kind: String = "",
    /** A print product's text and options (JSON), so it can be opened again and changed. */
    val params: String = "",
    /** Liked by the user: listed under its own tab and never cleared away. */
    val favorite: Boolean = false,
    /** The first project made from the same photo, when this one was made again from it; empty = this is the first. */
    val origin: String = "",
    /** The album the user put it in; empty = none. */
    val album: String = "",
) {
    /** The same for every project made from one photo. */
    val photo: String get() = origin.ifEmpty { id }

    /** Gallery tab: "sr", "sg" or "craft". */
    val group: String get() = when {
        kind == Generator.TRIPOSG.name || (kind.isEmpty() && Stage.DENOISE.name in timings) -> "sg"
        kind == Generator.TRIPOSR.name || (kind.isEmpty() && backend != "—") -> "sr"
        else -> "craft"
    }
    /** The picture the model was made from, for "create again" (thumbnail only for older projects). */
    fun source(ctx: Context): Bitmap? = (File(dir(ctx), "source.jpg").takeIf { it.exists() } ?: File(dir(ctx), "thumb.png")
        .takeIf { it.exists() })?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** The photo itself was kept, not only a small picture of the model. */
    fun hasPhoto(ctx: Context) = group != "craft" && File(dir(ctx), "source.jpg").exists()

    /** Image -> mesh with vertex colors (encode, density field, surface, colors). */
    val geometrySeconds: Double get() = listOf(Stage.ENCODE, Stage.DENOISE, Stage.FIELD, Stage.SURFACE, Stage.COLOR).sumOf { timings[it.name] ?: 0.0 }
    val textureSeconds: Double? get() = timings[Stage.TEXTURE.name]

    fun dir(ctx: Context) = File(File(ctx.filesDir, "projects"), id)
    fun thumb(ctx: Context): Bitmap? = File(dir(ctx), "thumb.png").takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.absolutePath) }
    /** The model itself, drawn from the front-right ([MeshRender]); null until drawn. */
    fun render(ctx: Context): Bitmap? = File(dir(ctx), "render.png").takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.absolutePath) }
    val date: String get() = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(Date(created))
}
