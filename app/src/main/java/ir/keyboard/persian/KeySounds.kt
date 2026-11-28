package ir.keyboard.persian

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.random.Random

/**
 * Real recorded mechanical-switch sound packs (from the open-source kbsim
 * project, MIT licensed — github.com/tplai/kbsim), bundled in
 * assets/sounds/<pack>/: five generic press variants (g0..g4), dedicated
 * space/back/enter presses where the pack has them, and a softer release
 * click (rel) played when the finger lifts.
 */
object KeySounds {

    data class Pack(val id: String, val name: String)

    val PACKS: List<Pack> = listOf(
        Pack("mxblue", "چری آبی · کلیکی"),
        Pack("mxbrown", "چری قهوه‌ای · لمسی"),
        Pack("mxblack", "چری مشکی · خطی"),
        Pack("redink", "گاترون قرمز · خطی"),
        Pack("blackink", "گاترون مشکی · خطی"),
        Pack("turquoise", "فیروزه‌ای · لمسی"),
        Pack("alpaca", "آلپاکا · خطی"),
        Pack("cream", "کرمی · خطی"),
        Pack("holypanda", "هولی پاندا · لمسی"),
        Pack("boxnavy", "باکس سرمه‌ای · کلیکی"),
        Pack("bluealps", "آلپس آبی · کلیکی"),
        Pack("buckling", "فنری کلاسیک · IBM"),
        Pack("topre", "توپره · نرم"),
    )

    fun isPack(id: String): Boolean = PACKS.any { it.id == id }
    fun nameOf(id: String): String = PACKS.firstOrNull { it.id == id }?.name ?: id

    enum class Kind { GENERIC, SPACE, BACK, ENTER }

    private var pool: SoundPool? = null
    private var loadedPack: String? = null
    private val genericIds = mutableListOf<Int>()
    private var spaceId = -1
    private var backId = -1
    private var enterId = -1
    private var releaseId = -1

    private fun newPool(): SoundPool {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attrs).build()
    }

    @Synchronized
    fun ensure(context: Context) {
        val pack = contextPack(context)
        if (pool != null && loadedPack == pack) return
        try {
            pool?.release()
            val sp = newPool()
            genericIds.clear()
            spaceId = -1; backId = -1; enterId = -1; releaseId = -1
            val am = context.assets
            fun load(name: String): Int = try {
                am.openFd("sounds/$pack/$name").use { sp.load(it, 1) }
            } catch (e: Exception) {
                -1
            }
            for (i in 0..4) {
                val id = load("g$i.mp3")
                if (id > 0) genericIds += id
            }
            spaceId = load("space.mp3")
            backId = load("back.mp3")
            enterId = load("enter.mp3")
            releaseId = load("rel.mp3")
            pool = sp
            loadedPack = pack
        } catch (e: Exception) {
            // sounds are decorative; never crash the keyboard over them
        }
    }

    private fun contextPack(context: Context): String {
        val id = Prefs(context).keySoundPack
        return if (isPack(id)) id else "mxblue"
    }

    fun playKey(context: Context, kind: Kind) {
        ensure(context)
        val sp = pool ?: return
        val id = when (kind) {
            Kind.SPACE -> spaceId
            Kind.BACK -> backId
            Kind.ENTER -> enterId
            Kind.GENERIC -> -1
        }.takeIf { it > 0 } ?: genericIds.randomOrNull() ?: return
        try {
            sp.play(id, 0.95f, 0.95f, 1, 0, Random.nextFloat() * 0.06f + 0.97f)
        } catch (e: Exception) {
        }
    }

    /** The softer click of the switch resetting as the finger lifts. */
    fun playRelease(context: Context) {
        ensure(context)
        val sp = pool ?: return
        if (releaseId <= 0) return
        try {
            sp.play(releaseId, 0.32f, 0.32f, 0, 0, Random.nextFloat() * 0.1f + 1.02f)
        } catch (e: Exception) {
        }
    }

    // ------------------------------------------------------------ settings preview

    private var previewPool: SoundPool? = null

    /** Play one generic press of the given pack (settings page preview). */
    fun preview(context: Context, packId: String) {
        try {
            previewPool?.release()
            val sp = newPool()
            previewPool = sp
            val id = context.assets.openFd("sounds/$packId/g${Random.nextInt(5)}.mp3")
                .use { sp.load(it, 1) }
            sp.setOnLoadCompleteListener { pool2, sampleId, status ->
                if (status == 0) {
                    try {
                        pool2.play(sampleId, 1f, 1f, 1, 0, 1f)
                    } catch (e: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
        }
    }
}
