package com.thirteenthstar.hoshiyo

import android.app.AlertDialog
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var constellationView: ConstellationView
    private lateinit var controlsPanel: LinearLayout
    private lateinit var tapSyncBtn: Button
    private lateinit var statusText: TextView

    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    private var isTapSyncing = false
    private var rawWordsToSync = listOf<String>()
    private var syncIndex = 0
    private val recordedTimestamps = mutableListOf<Pair<Long, String>>()

    private val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { loadAudio(it) }
    }

    private val pickLrcLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { loadLrcFile(it) }
    }

    private val ticker = object : Runnable {
        override fun run() {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    constellationView.updatePlaybackTime(mp.currentPosition.toLong())
                }
            }
            handler.postDelayed(this, 16L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        constellationView = findViewById(R.id.constellationView)
        controlsPanel = findViewById(R.id.controlsPanel)
        tapSyncBtn = findViewById(R.id.btnTapSync)
        statusText = findViewById(R.id.txtStatus)

        constellationView.setOnClickListener {
            if (!isTapSyncing) {
                controlsPanel.visibility = if (controlsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        findViewById<Button>(R.id.btnPickAudio).setOnClickListener {
            pickAudioLauncher.launch(arrayOf("audio/*"))
        }

        findViewById<Button>(R.id.btnPickLrc).setOnClickListener {
            pickLrcLauncher.launch(arrayOf("*/*"))
        }

        findViewById<Button>(R.id.btnStartTapSync).setOnClickListener {
            openLyricsPasteDialog()
        }

        findViewById<Button>(R.id.btnPlayPause).setOnClickListener {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.pause() else mp.start()
            }
        }

        tapSyncBtn.setOnClickListener {
            recordNextWordTap()
        }

        handler.post(ticker)
    }

    private fun loadAudio(uri: Uri) {
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer.create(this, uri)
        statusText.text = "TRACK LOADED • READY"
    }

    private fun loadLrcFile(uri: Uri) {
        val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return
        val nodes = LrcEngine.parseLrc(text)
        constellationView.setConstellation(nodes)
        statusText.text = "LOADED ${nodes.size} STARS"
    }

    private fun openLyricsPasteDialog() {
        if (mediaPlayer == null) {
            Toast.makeText(this, "Pick an MP3 track first!", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            hint = "Paste song lyrics here..."
            minLines = 5
        }
        AlertDialog.Builder(this)
            .setTitle("HOSHI YO • TAP-TO-SYNC STUDIO")
            .setView(input)
            .setPositiveButton("START SYNC") { _, _ ->
                rawWordsToSync = input.text.toString().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (rawWordsToSync.isNotEmpty()) {
                    startTapSyncSession()
                }
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun startTapSyncSession() {
        isTapSyncing = true
        syncIndex = 0
        recordedTimestamps.clear()
        tapSyncBtn.visibility = View.VISIBLE
        tapSyncBtn.text = "TAP ON: \"${rawWordsToSync[0]}\""
        mediaPlayer?.seekTo(0)
        mediaPlayer?.start()
    }

    private fun recordNextWordTap() {
        val mp = mediaPlayer ?: return
        if (syncIndex < rawWordsToSync.size) {
            val currentMs = mp.currentPosition.toLong()
            recordedTimestamps.add(currentMs to rawWordsToSync[syncIndex])
            constellationView.setConstellation(LrcEngine.buildStarMap(recordedTimestamps))
            syncIndex++

            if (syncIndex < rawWordsToSync.size) {
                tapSyncBtn.text = "TAP ON: \"${rawWordsToSync[syncIndex]}\""
            } else {
                isTapSyncing = false
                tapSyncBtn.visibility = View.GONE
                statusText.text = "SYNC COMPLETE • ${recordedTimestamps.size} STARS MAPPED"
                mp.seekTo(0)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        mediaPlayer?.release()
    }
}
