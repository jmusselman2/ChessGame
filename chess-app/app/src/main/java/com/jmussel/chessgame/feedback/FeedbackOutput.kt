package com.jmussel.chessgame.feedback

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.jmussel.chessgame.R

/** Where a cue becomes a sound and a vibration. */
interface FeedbackOutput {
    /** Whether this device can vibrate at all; without it the Haptics switch is disabled. */
    val canVibrate: Boolean

    /** Plays [cue]'s sound when [sound] and its haptic pattern when [haptics], as the device allows. */
    fun play(
        cue: Cue,
        sound: Boolean,
        haptics: Boolean,
    )
}

/** Plays nothing: the default where there is no device, as in tests. */
object SilentFeedbackOutput : FeedbackOutput {
    override val canVibrate: Boolean = true

    override fun play(
        cue: Cue,
        sound: Boolean,
        haptics: Boolean,
    ) = Unit
}

/**
 * The device's speaker and vibrator (`D109`, amended 2026-12-17).
 *
 * Sound plays at media volume through a [SoundPool], and never requests audio focus, so the
 * player's music keeps playing. It is silent in silent or vibrate ringer mode and while Do Not
 * Disturb is on, which are checked here rather than assumed from muted media. Below API 23 there
 * is no Do Not Disturb to ask, and the ringer mode alone decides.
 *
 * Haptics follow the system's touch-feedback setting, and use one pattern per cue.
 */
class AndroidFeedbackOutput(
    context: Context,
) : FeedbackOutput {
    private val context = context.applicationContext
    private val audio = this.context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notifications = this.context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            this.context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            this.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private val pool: SoundPool =
        SoundPool
            .Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()

    private val loaded = mutableSetOf<Int>()
    private val sounds: Map<Cue, Int>

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded += id } }
        sounds = SOUND_FILES.mapValues { (_, file) -> pool.load(this.context, file, 1) }
    }

    override val canVibrate: Boolean
        get() = vibrator?.hasVibrator() == true

    override fun play(
        cue: Cue,
        sound: Boolean,
        haptics: Boolean,
    ) {
        if (sound && soundAllowed()) {
            val id = sounds.getValue(cue)
            if (synchronized(loaded) { id in loaded }) pool.play(id, 1f, 1f, 1, 0, 1f)
        }
        if (haptics && canVibrate && touchFeedbackOn()) vibrate(Haptics.patternFor(cue))
    }

    private fun soundAllowed(): Boolean {
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return notifications?.currentInterruptionFilter.let {
            it == null ||
                it == NotificationManager.INTERRUPTION_FILTER_ALL ||
                it == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }
    }

    private fun touchFeedbackOn(): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1

    @SuppressLint("MissingPermission") // VIBRATE is declared in the manifest.
    private fun vibrate(pattern: LongArray) {
        val device = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            device.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            device.vibrate(pattern, -1)
        }
    }

    private companion object {
        val SOUND_FILES =
            mapOf(
                Cue.MOVE to R.raw.feedback_move,
                Cue.CAPTURE to R.raw.feedback_capture,
                Cue.CHECK to R.raw.feedback_check,
                Cue.WIN to R.raw.feedback_win,
                Cue.LOSS to R.raw.feedback_loss,
                Cue.DRAW to R.raw.feedback_draw,
                Cue.REQUEST to R.raw.feedback_request,
            )
    }
}

/** The haptic pattern for each cue: distinct, short, and all-or-nothing behind one switch. */
object Haptics {
    /** Off and on durations in milliseconds, starting with the pause before the first pulse. */
    fun patternFor(cue: Cue): LongArray =
        when (cue) {
            Cue.MOVE -> longArrayOf(0, 18)
            Cue.CAPTURE -> longArrayOf(0, 22, 60, 30)
            Cue.CHECK -> longArrayOf(0, 25, 50, 25, 50, 25)
            Cue.WIN -> longArrayOf(0, 40, 70, 40, 70, 110)
            Cue.LOSS -> longArrayOf(0, 110, 90, 60)
            Cue.DRAW -> longArrayOf(0, 60, 90, 60)
            Cue.REQUEST -> longArrayOf(0, 14, 45, 14)
        }
}
