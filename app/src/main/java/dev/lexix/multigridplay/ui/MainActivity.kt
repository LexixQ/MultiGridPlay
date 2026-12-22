package dev.lexix.multigridplay.ui

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.player.SlotPlayerHost

@UnstableApi
class MainActivity : AppCompatActivity(), VideoSlotView.Callbacks {

    private lateinit var binding: ActivityMainBinding
    private lateinit var slotViews: List<VideoSlotView>
    private lateinit var playerHosts: List<SlotPlayerHost>

    private var state: MultiPlayerState = MultiPlayerState()
    private var pendingSinglePickSlot: Int = 0
    private var isLaunchingPicker: Boolean = false
    private var resumeSlotsAfterPicker: Set<Int> = emptySet()

    private val uiHandler = Handler(Looper.getMainLooper())
    private val timelineTicker = object : Runnable {
        override fun run() {
            updateVisibleTimelines()
            uiHandler.postDelayed(this, TIMELINE_TICK_MS)
        }
    }

    private val openSingleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                val displayName = resolveDisplayName(uri)
                updateState(state.assignSingle(pendingSinglePickSlot, uri.toString(), displayName))
            }
        }

    private val openMultipleDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uris.isNotEmpty()) {
                val items = uris.take(MultiPlayerState.MAX_SLOTS).map { uri ->
                    uri.toString() to resolveDisplayName(uri)
                }
                val preferHorizontal = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                updateState(state.assignMultiple(items, preferHorizontal = preferHorizontal))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarInsets()

        slotViews = listOf(binding.slot0, binding.slot1, binding.slot2, binding.slot3)
        playerHosts = List(MultiPlayerState.MAX_SLOTS) { index ->
            SlotPlayerHost(
                context = this,
                slotIndex = index,
                onPlayingStateChanged = { slotIdx, isPlaying ->
                    handlePlayerPlayingStateChanged(slotIdx, isPlaying)
                },
                onPlaybackError = { slotIdx, message ->
                    updateState(state.setError(slotIdx, message))
                }
            )
        }

        slotViews.forEachIndexed { index, slotView ->
            slotView.configure(index, this)
            playerHosts[index].bindView(slotView.playerView)
        }

        setupTopBarListeners()
        setupBackNavigation()

        val initialMode = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            LayoutMode.DUAL_HORIZONTAL
        } else {
            LayoutMode.DUAL_VERTICAL
        }
        state = state.withLayoutMode(initialMode)
        applyGridConstraints()
        updateState(state)
    }

    override fun onStart() {
        super.onStart()
        uiHandler.removeCallbacks(timelineTicker)
        uiHandler.post(timelineTicker)
    }

    override fun onStop() {
        super.onStop()
        uiHandler.removeCallbacks(timelineTicker)

        if (isLaunchingPicker) {
            resumeSlotsAfterPicker = state.visibleSlotIndices()
                .filter { state.slots[it].hasMedia && state.slots[it].isPlaying }
                .toSet()
            playerHosts.forEach { it.pauseForLifecycle() }
        } else {
            resumeSlotsAfterPicker = emptySet()
            if (state.hasAnyVisiblePlaying()) {
                updateState(state.setAllVisiblePlaying(false))
            } else {
                playerHosts.forEach { it.pauseForLifecycle() }
            }
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(timelineTicker)
        playerHosts.forEach { it.release() }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (state.soloSlotIndex == null && state.layoutMode.isFlippable) {
            val isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
            val adaptedMode = when {
                state.layoutMode.isDual -> if (isLandscape) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
                state.layoutMode.isTriple -> if (isLandscape) LayoutMode.TRIPLE_HORIZONTAL else LayoutMode.TRIPLE_VERTICAL
                else -> state.layoutMode
            }
            if (adaptedMode != state.layoutMode) {
                updateState(state.withLayoutMode(adaptedMode))
            }
        }
    }

    // region VideoSlotView.Callbacks
    override fun onPickVideo(slotIndex: Int) {
        pendingSinglePickSlot = slotIndex
        isLaunchingPicker = true
        openSingleDocumentLauncher.launch(arrayOf("video/*"))
    }

    override fun onToggleControls(slotIndex: Int) {
        updateState(state.toggleControls(slotIndex))
    }

    override fun onTogglePlayPause(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        updateState(state.setPlaying(slotIndex, !slot.isPlaying))
    }

    override fun onSeekTo(slotIndex: Int, positionMs: Long) {
        playerHosts.getOrNull(slotIndex)?.seekTo(positionMs)
        updateVisibleTimelines()
    }

    override fun onVolumeChanged(slotIndex: Int, volume: Float) {
        updateState(state.setVolume(slotIndex, volume))
    }

    override fun onToggleMute(slotIndex: Int) {
        updateState(state.toggleMute(slotIndex))
    }

    override fun onToggleLoop(slotIndex: Int) {
        updateState(state.toggleLoop(slotIndex))
    }

    override fun onCycleSpeed(slotIndex: Int) {
        updateState(state.cycleSpeed(slotIndex))
    }

    override fun onToggleResize(slotIndex: Int) {
        updateState(state.toggleResize(slotIndex))
    }

    override fun onToggleSolo(slotIndex: Int) {
        updateState(state.toggleSolo(slotIndex))
    }

    override fun onClearSlot(slotIndex: Int) {
        updateState(state.clearSlot(slotIndex))
    }
    // endregion

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    state.isImmersive -> updateState(state.withImmersive(false))
                    state.soloSlotIndex != null -> updateState(state.exitSolo())
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun setupTopBarListeners() {
        binding.btnLayout1.setOnClickListener {
            updateState(state.withLayoutMode(LayoutMode.SINGLE))
        }
        binding.btnLayout2.setOnClickListener {
            val mode = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                LayoutMode.DUAL_HORIZONTAL
            } else {
                LayoutMode.DUAL_VERTICAL
            }
            updateState(state.withLayoutMode(mode))
        }
        binding.btnLayout3.setOnClickListener {
            val mode = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                LayoutMode.TRIPLE_HORIZONTAL
            } else {
                LayoutMode.TRIPLE_VERTICAL
            }
            updateState(state.withLayoutMode(mode))
        }
        binding.btnLayout4.setOnClickListener {
            updateState(state.withLayoutMode(LayoutMode.QUAD))
        }
        binding.btnFlipLayout.setOnClickListener {
            updateState(state.flipOrientation())
        }
        binding.btnExitSolo.setOnClickListener {
            updateState(state.exitSolo())
        }
        binding.btnPickMulti.setOnClickListener {
            isLaunchingPicker = true
            openMultipleDocumentsLauncher.launch(arrayOf("video/*"))
        }
        binding.btnPlayAll.setOnClickListener {
            updateState(state.setAllVisiblePlaying(true))
        }
        binding.btnPauseAll.setOnClickListener {
            updateState(state.setAllVisiblePlaying(false))
        }
        binding.btnSyncAll.setOnClickListener {
            state.visibleSlotIndices().forEach { idx ->
                if (state.slots[idx].hasMedia) {
                    playerHosts[idx].seekToStart()
                }
            }
            updateState(state.setAllVisiblePlaying(true))
            updateVisibleTimelines()
        }
        binding.btnImmersive.setOnClickListener {
            updateState(state.withImmersive(true))
        }
        binding.btnRestoreBar.setOnClickListener {
            updateState(state.withImmersive(false))
        }
        binding.btnPrivacy.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.privacy_title)
                .setMessage(R.string.privacy_body)
                .setPositiveButton(R.string.ok, null)
                .show()
        }
    }

    private fun restorePickerPausedSlots() {
        if (resumeSlotsAfterPicker.isEmpty()) return
        var next = state
        resumeSlotsAfterPicker.forEach { idx ->
            if (next.slots[idx].hasMedia) {
                next = next.setPlaying(idx, true)
            }
        }
        resumeSlotsAfterPicker = emptySet()
        updateState(next)
    }

    private fun handlePlayerPlayingStateChanged(slotIndex: Int, isPlaying: Boolean) {
        if (isLaunchingPicker) return
        val current = state.slots.getOrNull(slotIndex) ?: return
        if (current.hasMedia && current.isPlaying != isPlaying) {
            state = state.setPlaying(slotIndex, isPlaying)
            slotViews[slotIndex].render(state.slots[slotIndex], state.soloSlotIndex == slotIndex)
            syncKeepScreenOn()
        }
    }

    private fun updateState(newState: MultiPlayerState) {
        val layoutChanged = state.layoutMode != newState.layoutMode || state.soloSlotIndex != newState.soloSlotIndex
        val immersiveChanged = state.isImmersive != newState.isImmersive
        state = newState

        renderTopBar()
        if (layoutChanged) {
            applyGridConstraints()
        }
        if (immersiveChanged) {
            applyImmersiveUi(state.isImmersive)
        }

        val isSolo = state.soloSlotIndex != null
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            val slotState = state.slots[i]
            playerHosts[i].applyState(slotState)
            slotViews[i].render(slotState, isSolo && state.soloSlotIndex == i)
        }

        syncKeepScreenOn()
        updateVisibleTimelines()
    }

    private fun renderTopBar() {
        val inSolo = state.soloSlotIndex != null
        binding.btnLayout1.setBackgroundResource(
            if (!inSolo && state.layoutMode == LayoutMode.SINGLE) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout2.setBackgroundResource(
            if (!inSolo && state.layoutMode.isDual) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout3.setBackgroundResource(
            if (!inSolo && state.layoutMode.isTriple) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout4.setBackgroundResource(
            if (!inSolo && state.layoutMode == LayoutMode.QUAD) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnFlipLayout.visibility = if (!inSolo && state.layoutMode.isFlippable) View.VISIBLE else View.GONE
        binding.btnExitSolo.visibility = if (inSolo) View.VISIBLE else View.GONE

        binding.topBarScroll.visibility = if (state.isImmersive) View.GONE else View.VISIBLE
        val anyControlsVisible = state.visibleSlotIndices().any { state.slots[it].controlsVisible }
        binding.btnRestoreBar.visibility = if (state.isImmersive && (anyControlsVisible || !state.hasAnyVisiblePlaying())) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun applyGridConstraints() {
        val set = ConstraintSet()
        set.clone(binding.slotContainer)

        val ids = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3)
        ids.forEach { id ->
            set.clear(id, ConstraintSet.TOP)
            set.clear(id, ConstraintSet.BOTTOM)
            set.clear(id, ConstraintSet.START)
            set.clear(id, ConstraintSet.END)
            set.setVisibility(id, View.GONE)
        }

        val solo = state.soloSlotIndex
        if (solo != null) {
            constrainFull(set, ids[solo])
        } else {
            when (state.layoutMode) {
                LayoutMode.SINGLE -> {
                    constrainFull(set, ids[0])
                }
                LayoutMode.DUAL_VERTICAL -> {
                    constrainBox(set, ids[0], ConstraintSet.PARENT_ID, R.id.guideH50, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, ids[1], R.id.guideH50, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                }
                LayoutMode.DUAL_HORIZONTAL -> {
                    constrainBox(set, ids[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV50)
                    constrainBox(set, ids[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV50, ConstraintSet.PARENT_ID)
                }
                LayoutMode.TRIPLE_VERTICAL -> {
                    constrainBox(set, ids[0], ConstraintSet.PARENT_ID, R.id.guideH33, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, ids[1], R.id.guideH33, R.id.guideH66, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, ids[2], R.id.guideH66, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                }
                LayoutMode.TRIPLE_HORIZONTAL -> {
                    constrainBox(set, ids[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV33)
                    constrainBox(set, ids[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV33, R.id.guideV66)
                    constrainBox(set, ids[2], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV66, ConstraintSet.PARENT_ID)
                }
                LayoutMode.QUAD -> {
                    constrainBox(set, ids[0], ConstraintSet.PARENT_ID, R.id.guideH50, ConstraintSet.PARENT_ID, R.id.guideV50)
                    constrainBox(set, ids[1], ConstraintSet.PARENT_ID, R.id.guideH50, R.id.guideV50, ConstraintSet.PARENT_ID)
                    constrainBox(set, ids[2], R.id.guideH50, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideV50)
                    constrainBox(set, ids[3], R.id.guideH50, ConstraintSet.PARENT_ID, R.id.guideV50, ConstraintSet.PARENT_ID)
                }
            }
        }

        set.applyTo(binding.slotContainer)
    }

    private fun constrainFull(set: ConstraintSet, id: Int) {
        constrainBox(set, id, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
    }

    private fun constrainBox(
        set: ConstraintSet,
        id: Int,
        topTarget: Int,
        bottomTarget: Int,
        startTarget: Int,
        endTarget: Int
    ) {
        set.setVisibility(id, View.VISIBLE)
        val topSide = if (topTarget == ConstraintSet.PARENT_ID) ConstraintSet.TOP else ConstraintSet.BOTTOM
        val bottomSide = if (bottomTarget == ConstraintSet.PARENT_ID) ConstraintSet.BOTTOM else ConstraintSet.TOP
        val startSide = if (startTarget == ConstraintSet.PARENT_ID) ConstraintSet.START else ConstraintSet.END
        val endSide = if (endTarget == ConstraintSet.PARENT_ID) ConstraintSet.END else ConstraintSet.START

        set.connect(id, ConstraintSet.TOP, topTarget, topSide)
        set.connect(id, ConstraintSet.BOTTOM, bottomTarget, bottomSide)
        set.connect(id, ConstraintSet.START, startTarget, startSide)
        set.connect(id, ConstraintSet.END, endTarget, endSide)
    }

    private fun applyImmersiveUi(immersive: Boolean) {
        val controller = WindowInsetsControllerCompat(window, binding.root)
        if (immersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainColumn) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun syncKeepScreenOn() {
        if (state.hasAnyVisiblePlaying()) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun updateVisibleTimelines() {
        state.visibleSlotIndices().forEach { idx ->
            val slot = state.slots[idx]
            if (slot.hasMedia && slot.controlsVisible) {
                val host = playerHosts[idx]
                slotViews[idx].updateTimeline(host.currentPositionMs(), host.durationMs())
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        }
    }

    companion object {
        private const val TIMELINE_TICK_MS: Long = 250L
    }
}
