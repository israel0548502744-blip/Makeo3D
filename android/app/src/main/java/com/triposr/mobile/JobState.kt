package com.triposr.mobile

import android.graphics.Bitmap

data class JobState(
    val stage: Stage = Stage.LOAD,
    val stageProgress: Float = 0f,
    val status: String = "",
    val error: String? = null,
    val done: Boolean = false,
    val startedAt: Long = System.currentTimeMillis(),
    val backend: Backend = Backend.GPU,
    /** Stages this job goes through (they differ per generator). */
    val plan: List<Stage> = Generator.TRIPOSR.stages,
    /** The name of the model at work, for the progress screen. */
    val model: String = "",
    /** Which photo of the queue this is, how many were tried in all (once done) and how many failed. */
    val number: Int = 1,
    val total: Int = 1,
    val failed: Int = 0,
) {
    /** What the user sees for [s]: the shape step names the model that runs it. */
    fun label(s: Stage): String = if (s == Stage.DENOISE && model.isNotEmpty()) tr("בניית הצורה ({0})", model) else s.label

    /** 0..1 over the whole pipeline, weighted by how long each stage usually takes. */
    val overall: Float
        get() {
            if (done) return 1f
            var sum = 0f
            for (s in plan) {
                if (s.ordinal < stage.ordinal) sum += s.weight
                else if (s == stage) sum += s.weight * stageProgress
            }
            return (sum / plan.sumOf { it.weight.toDouble() }.toFloat()).coerceIn(0f, 1f)
        }
}

/** What the model will be given: the 512 px frame after background removal, and warnings about it. */
class Preview(
    val source: Bitmap,
    val removeBackground: Boolean,
    val framed: Bitmap,
    val issues: List<ImageIssue>,
    /** The image actually processed: [source], or its 4x upscale when that extra is on. */
    val work: Bitmap = source,
    /** Tap-to-select points in [work] pixels; when set they decide the object instead of background removal. */
    val points: List<Pair<Float, Float>> = emptyList(),
    /** [work] with everything outside the selection dimmed, shown while tapping. */
    val selection: Bitmap? = null,
    /** [work] with the foreground as alpha, before framing (TripoSG frames it its own way). */
    val cut: Bitmap? = null,
)
