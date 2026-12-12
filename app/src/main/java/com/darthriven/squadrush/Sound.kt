package com.darthriven.squadrush

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

enum class Sfx(val res: Int) {
    SHOT(R.raw.sfx_shot), HIT(R.raw.sfx_hit), POP(R.raw.sfx_pop), BOOM(R.raw.sfx_boom), CRATE(R.raw.sfx_crate),
    GATE_GOOD(R.raw.sfx_gate_good), GATE_BAD(R.raw.sfx_gate_bad), LAUNCH(R.raw.sfx_launch), CLASH(R.raw.sfx_clash),
    BASE_HIT(R.raw.sfx_base_hit), CHAMPION(R.raw.sfx_champion), WIN(R.raw.sfx_win), LOSE(R.raw.sfx_lose),
    CLICK(R.raw.sfx_click), COIN(R.raw.sfx_coin), UPGRADE(R.raw.sfx_upgrade),
}

class Sound(private val ctx: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val ids = Sfx.entries.associateWith { pool.load(ctx, it.res, 1) }
    private var music: MediaPlayer? = null
    private val lastPlay = LongArray(Sfx.entries.size)

    var sfxOn = true
    var musicOn = true
        set(v) {
            field = v
            if (v) resumeMusic() else pauseMusic()
        }

    fun play(s: Sfx, volume: Float = 1f, rate: Float = 1f, minGapMs: Long = 40) {
        if (!sfxOn) return
        val now = System.currentTimeMillis()
        if (now - lastPlay[s.ordinal] < minGapMs) return
        lastPlay[s.ordinal] = now
        val id = ids[s] ?: return
        pool.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun resumeMusic() {
        if (!musicOn) return
        try {
            val mp = music ?: MediaPlayer.create(ctx, R.raw.music_loop)?.also {
                it.isLooping = true
                it.setVolume(0.28f, 0.28f)
                music = it
            }
            if (mp != null && !mp.isPlaying) mp.start()
        } catch (_: Exception) {
        }
    }

    fun pauseMusic() {
        try {
            music?.takeIf { it.isPlaying }?.pause()
        } catch (_: Exception) {
        }
    }

    fun release() {
        try { music?.release() } catch (_: Exception) {}
        music = null
        pool.release()
    }
}
