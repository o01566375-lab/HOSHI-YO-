package com.thirteenthstar.hoshiyo

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import java.util.regex.Pattern

class MainActivity : AppCompatActivity() {

    private data class LyricLine(val timeMs: Long, val text: String)

    private var mediaPlayer: MediaPlayer? = null
    private val syncHandler = Handler(Looper.getMainLooper())
    private var syncedLines: List<LyricLine> = emptyList()
    private var rawLyricsText: String = ""
    private var lastRenderedIndex = -1
    private var isHudHidden = false

    private lateinit var starfieldView: StarfieldView
    private lateinit var tvPrevLyric: TextView
    private lateinit var tvCurrentLyric: TextView
    private lateinit var tvNextLyric: TextView
    private lateinit var tvSongTitle: TextView
    private lateinit var tvSyncBadge: TextView
    private lateinit var tvTimeElapsed: TextView
    private lateinit var tvTimeTotal: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var seekBarAudio: SeekBar

    private val syncRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null && mp.isPlaying) {
                val pos = mp.currentPosition
                seekBarAudio.progress = pos
                tvTimeElapsed.text = formatTime(pos)
                updateLyricForPosition(pos.toLong())
            }
            syncHandler.postDelayed(this, 90L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        starfieldView = findViewById(R.id.starfieldView)
        tvPrevLyric = findViewById(R.id.tvPrevLyric)
        tvCurrentLyric = findViewById(R.id.tvCurrentLyric)
        tvNextLyric = findViewById(R.id.tvNextLyric)
        tvSongTitle = findViewById(R.id.tvSongTitle)
        tvSyncBadge = findViewById(R.id.tvSyncBadge)
        tvTimeElapsed = findViewById(R.id.tvTimeElapsed)
        tvTimeTotal = findViewById(R.id.tvTimeTotal)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        seekBarAudio = findViewById(R.id.seekBarAudio)

        val topGlassBar = findViewById<View>(R.id.topGlassBar)
        val bottomGlassDock = findViewById<View>(R.id.bottomGlassDock)
        val btnCycleGlow = findViewById<TextView>(R.id.btnCycleGlow)

        val prefs = getSharedPreferences("hoshi_yo_prefs", MODE_PRIVATE)
        val glowNames = arrayOf("CYAN", "VIOLET", "WHITE")
        val glowShadowColors = intArrayOf(0xCC00F0FF.toInt(), 0xDDA855F7.toInt(), 0xCCF8FAFC.toInt())
        val glowTextColors = intArrayOf(0xFFF8FAFC.toInt(), 0xFFF3E8FF.toInt(), 0xFFFFFFFF.toInt())
        val glowAccentColors = intArrayOf(0xFF00F0FF.toInt(), 0xFFC084FC.toInt(), 0xFFE2E8F0.toInt())

        var glowIndex = prefs.getInt("lyric_glow_index", 0) % glowNames.size
        fun applyGlowPreset(idx: Int) {
            btnCycleGlow.text = glowNames[idx]
            btnCycleGlow.setTextColor(glowAccentColors[idx])
            tvCurrentLyric.setTextColor(glowTextColors[idx])
            tvCurrentLyric.setShadowLayer(20f, 0f, 0f, glowShadowColors[idx])
            tvSyncBadge.setTextColor(glowAccentColors[idx])
        }
        applyGlowPreset(glowIndex)

        btnCycleGlow.setOnClickListener {
            glowIndex = (glowIndex + 1) % glowNames.size
            prefs.edit().putInt("lyric_glow_index", glowIndex).apply()
            applyGlowPreset(glowIndex)
        }

        val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) loadAudio(uri)
        }

        findViewById<View>(R.id.btnPickSong).setOnClickListener {
            pickAudioLauncher.launch("audio/*")
        }

        findViewById<View>(R.id.btnEditLyrics).setOnClickListener {
            showLyricsDialog()
        }

        findViewById<View>(R.id.btnHideHud).setOnClickListener {
            isHudHidden = true
            topGlassBar.animate().alpha(0f).setDuration(200L).withEndAction {
                topGlassBar.visibility = View.GONE
            }.start()
            bottomGlassDock.animate().alpha(0f).setDuration(200L).withEndAction {
                bottomGlassDock.visibility = View.GONE
            }.start()
            Toast.makeText(this, "Tap anywhere on screen to bring controls back", Toast.LENGTH_SHORT).show()
        }

        starfieldView.setOnClickListener {
            if (isHudHidden) {
                isHudHidden = false
                topGlassBar.visibility = View.VISIBLE
                bottomGlassDock.visibility = View.VISIBLE
                topGlassBar.animate().alpha(1f).setDuration(200L).start()
                bottomGlassDock.animate().alpha(1f).setDuration(200L).start()
            }
        }

        btnPlayPause.setOnClickListener {
            val mp = mediaPlayer
            if (mp == null) {
                Toast.makeText(this, "Tap + AUDIO first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (mp.isPlaying) {
                mp.pause()
                btnPlayPause.text = "▶"
                starfieldView.setBeatEnergy(false)
            } else {
                mp.start()
                btnPlayPause.text = "❚❚"
                starfieldView.setBeatEnergy(true)
            }
        }

        seekBarAudio.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && mediaPlayer != null) {
                    mediaPlayer?.seekTo(progress)
                    tvTimeElapsed.text = formatTime(progress)
                    updateLyricForPosition(progress.toLong())
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        rawLyricsText = """
            [00:00.00] ✦ HOSHI YO ✦
            [00:03.00] Drift across the neon constellations
            [00:07.00] Pick an audio track to auto-fetch .LRC lyrics
            [00:11.00] Or tap CYAN / VIOLET / WHITE to switch glow
        """.trimIndent()
        rebuildSyncedLyrics()
        syncHandler.post(syncRunnable)
    }

    private fun loadAudio(uri: Uri) {
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(applicationContext, uri)
            prepare()
            setOnCompletionListener {
                btnPlayPause.text = "▶"
                starfieldView.setBeatEnergy(false)
            }
        }
        val duration = mediaPlayer?.duration ?: 0
        seekBarAudio.max = duration
        seekBarAudio.progress = 0
        tvTimeTotal.text = formatTime(duration)
        tvTimeElapsed.text = "00:00"

        val fileName = resolveFileName(uri)
        tvSongTitle.text = fileName
        tvSyncBadge.text = "SEARCHING LRC..."
        rebuildSyncedLyrics()

        LrcFetcher.fetchForAudioUri(this, uri, fileName) { fetched ->
            runOnUiThread {
                if (!fetched.isNullOrBlank()) {
                    rawLyricsText = fetched
                    rebuildSyncedLyrics()
                    Toast.makeText(this, "Synced lyrics loaded automatically!", Toast.LENGTH_SHORT).show()
                } else {
                    rebuildSyncedLyrics()
                }
            }
        }

        mediaPlayer?.start()
        btnPlayPause.text = "❚❚"
        starfieldView.setBeatEnergy(true)
    }

    private fun showLyricsDialog() {
        val input = EditText(this).apply {
            hint = "Paste .LRC ([00:12.50] Line) OR plain lyrics..."
            setText(rawLyricsText)
            minLines = 8
            maxLines = 14
            setPadding(36, 28, 36, 28)
        }
        AlertDialog.Builder(this)
            .setTitle("Auto-Sync Lyrics (.LRC or Plain)")
            .setView(input)
            .setPositiveButton("Apply") { _, _ ->
                rawLyricsText = input.text.toString()
                rebuildSyncedLyrics()
            }
            .setNeutralButton("Search Online") { _, _ ->
                val searchInput = EditText(this).apply {
                    hint = "Song title & artist (e.g. Reflections The Neighbourhood)"
                    setText(tvSongTitle.text.toString().substringBeforeLast("."))
                }
                AlertDialog.Builder(this)
                    .setTitle("Fetch .LRC from LRCLIB")
                    .setView(searchInput)
                    .setPositiveButton("Fetch") { _, _ ->
                        val q = searchInput.text.toString()
                        tvSyncBadge.text = "FETCHING..."
                        Thread {
                            val res = LrcFetcher.searchByQuery(q)
                            runOnUiThread {
                                if (!res.isNullOrBlank()) {
                                    rawLyricsText = res
                                    rebuildSyncedLyrics()
                                    Toast.makeText(this, "Loaded ${syncedLines.size} synced lines!", Toast.LENGTH_SHORT).show()
                                } else {
                                    rebuildSyncedLyrics()
                                    Toast.makeText(this, "No lyrics found for $q", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }.start()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun rebuildSyncedLyrics() {
        val lines = rawLyricsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            syncedLines = emptyList()
            lastRenderedIndex = -1
            return
        }

        val lrcPattern = Pattern.compile("^\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)$")
        val parsedLrc = mutableListOf<LyricLine>()

        for (line in lines) {
            val m = lrcPattern.matcher(line)
            if (m.matches()) {
                val min = m.group(1)?.toLongOrNull() ?: 0L
                val sec = m.group(2)?.toLongOrNull() ?: 0L
                val fracStr = m.group(3) ?: "0"
                val millis = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    else -> fracStr.take(3).toLongOrNull() ?: 0L
                }
                val text = m.group(4)?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    parsedLrc.add(LyricLine(min * 60_000L + sec * 1_000L + millis, text))
                }
            }
        }

        if (parsedLrc.isNotEmpty()) {
            syncedLines = parsedLrc.sortedBy { it.timeMs }
            tvSyncBadge.text = "LRC TIMED (${syncedLines.size})"
        } else {
            val totalDuration = (mediaPlayer?.duration ?: (lines.size * 3500)).coerceAtLeast(lines.size * 1500)
            val stepMs = totalDuration.toLong() / lines.size
            syncedLines = lines.mapIndexed { idx, text ->
                LyricLine(idx * stepMs, text)
            }
            tvSyncBadge.text = "SMART AUTO-PACE"
        }

        lastRenderedIndex = -1
        updateLyricForPosition((mediaPlayer?.currentPosition ?: 0).toLong())
    }

    private fun updateLyricForPosition(positionMs: Long) {
        if (syncedLines.isEmpty()) return
        var activeIdx = 0
        for (i in syncedLines.indices) {
            if (positionMs >= syncedLines[i].timeMs) {
                activeIdx = i
            } else {
                break
            }
        }
        if (activeIdx == lastRenderedIndex) return
        lastRenderedIndex = activeIdx

        tvPrevLyric.text = syncedLines.getOrNull(activeIdx - 1)?.text ?: ""
        tvCurrentLyric.text = syncedLines[activeIdx].text
        tvNextLyric.text = syncedLines.getOrNull(activeIdx + 1)?.text ?: ""

        tvCurrentLyric.alpha = 0.25f
        tvCurrentLyric.scaleX = 0.94f
        tvCurrentLyric.scaleY = 0.94f
        tvCurrentLyric.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .start()
    }

    private fun resolveFileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx) ?: "Audio Track"
            }
        }
        return uri.lastPathSegment ?: "Audio Track"
    }

    private fun formatTime(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
    }

    override fun onDestroy() {
        super.onDestroy()
        syncHandler.removeCallbacks(syncRunnable)
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
