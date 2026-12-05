package com.applicationtv.iptv.player

import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.annotation.OptIn
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.applicationtv.iptv.IptvApplication
import com.applicationtv.iptv.R
import com.applicationtv.iptv.data.AspectMode
import com.applicationtv.iptv.data.BufferSize
import com.applicationtv.iptv.data.Preferences
import com.applicationtv.iptv.data.Repository
import com.applicationtv.iptv.useWholeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Lecteur plein écran (ExoPlayer / Media3).
 *
 * Télécommande :
 *  - Direct : ▲ / ▼ ou CH+ / CH- pour changer de chaîne, OK pour les commandes.
 *  - Films et séries : ◀ / ▶ pour reculer / avancer de 10 s, OK pour les commandes.
 *  - Touche MENU (ou bouton « Format » des commandes) : change le format de l'image.
 *  - Téléphone : écarter deux doigts pour remplir l'écran (Zoom), les rapprocher pour revenir à l'original.
 *  - Cadenas : verrouille l'écran (les appuis sont ignorés jusqu'au déverrouillage).
 *  - Chromecast : diffuse la vidéo sur la TV (téléphones et tablettes).
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val app get() = IptvApplication.instance
    private lateinit var prefs: Preferences
    private lateinit var playerView: PlayerView
    private lateinit var infoView: TextView
    private var exoPlayer: ExoPlayer? = null
    private var aspect = AspectMode.FIT
    private var aspectButton: TextView? = null

    /** Barre de boutons affichée en haut à droite si la barre du lecteur est introuvable. */
    private var overlayBar: LinearLayout? = null

    // Verrouillage de l'écran
    private var locked = false
    private var lockGestureOnButton = false
    private lateinit var unlockButton: TextView

    // Chromecast
    private var cast: CastSupport? = null
    private var castActive = false
    private var castMessage: String? = null
    private var castStopPosition: Long? = null
    private var restartLocalOnStart = false
    private lateinit var castOverlay: LinearLayout
    private lateinit var castDeviceView: TextView
    private lateinit var castTitleView: TextView
    private lateinit var castStatusView: TextView
    private lateinit var castPlayPause: TextView
    private lateinit var castPrevious: TextView
    private lateinit var castNext: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val hideInfo = Runnable { infoView.visibility = View.GONE }
    private val hideUnlock = Runnable { unlockButton.visibility = View.GONE }
    private val retryRunnable = Runnable { reconnect() }
    private val zapRunnable = Runnable {
        val target = pendingIndex
        pendingIndex = -1
        if (target >= 0) play(target)
    }

    private var retryCount = 0
    private var pendingIndex = -1
    private var consumedKeyCode = KeyEvent.KEYCODE_UNKNOWN
    private var resumeOnStart = false
    private var epgJob: Job? = null
    private var epgText: String? = null

    private val items: List<PlayItem> get() = PlayerQueue.items
    private val current: PlayItem? get() = items.getOrNull(PlayerQueue.index)

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> retryCount = 0
                Player.STATE_ENDED -> onItemEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        // Après le lecteur (qui remet le format d'origine), on applique le format choisi.
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            handler.post { applyAspect() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (items.isEmpty()) {
            finish()
            return
        }
        prefs = app.settings.preferences
        aspect = prefs.aspect
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        useWholeScreen(window)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            setShowSubtitleButton(true)
            controllerShowTimeoutMs = 4_000
            keepScreenOn = true
            setControllerVisibilityListener(
                PlayerView.ControllerVisibilityListener { visibility ->
                    val item = current
                    if (visibility == View.VISIBLE && item != null) showInfo(infoText(item, null))
                    overlayBar?.visibility = visibility
                },
            )
        }
        infoView = TextView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START,
            ).apply { setMargins(dp(32), dp(24), dp(32), dp(24)) }
            setBackgroundColor(0xCC000000.toInt())
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(dp(16), dp(10), dp(16), dp(10))
            visibility = View.GONE
        }
        cast = CastSupport.create(this, castListener)
        root.addView(playerView)
        root.addView(buildCastOverlay())
        root.addView(infoView)
        root.addView(buildUnlockButton())
        addControlButtons(root)
        setContentView(root)
        hideSystemBars(root)
        keepControlsOutOfCutout(root)

        onBackPressedDispatcher.addCallback(this) {
            when {
                locked -> showUnlockButton()
                playerView.isControllerFullyVisible -> playerView.hideController()
                else -> finish()
            }
        }

        val player = buildPlayer()
        exoPlayer = player
        playerView.player = QueuePlayer(player)
        applyAspect()
        // Un Chromecast déjà connecté : la vidéo part directement sur la TV.
        if (cast?.isConnected == true) enterCastMode()
        play(PlayerQueue.index, firstStart = true)
    }

    // ------------------------------------------------------------------ Format de l'image

    /**
     * Boutons ajoutés à la barre des commandes du lecteur (à côté des sous-titres
     * et réglages) : Chromecast, cadenas et format de l'image.
     * Si cette barre est introuvable, ils sont affichés en haut à droite.
     */
    private fun addControlButtons(root: FrameLayout) {
        val format = pillText("Format").apply {
            contentDescription = "Format de l'image"
            setOnClickListener { cycleAspect() }
        }
        aspectButton = format
        val buttons = listOfNotNull(
            cast?.let { support ->
                iconButton(R.drawable.ic_cast, "Diffuser sur un Chromecast") { support.showDevicePicker() }
            },
            iconButton(R.drawable.ic_open_external, "Ouvrir avec un autre lecteur (VLC…)") { openInExternalPlayer() },
            iconButton(R.drawable.ic_lock, "Verrouiller l'écran") { lock() },
            format,
        )
        val controls = playerView.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_basic_controls)
        val bar = if (controls is LinearLayout) {
            controls
        } else {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                visibility = View.GONE
                root.addView(
                    this,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.END,
                    ).apply { setMargins(dp(24), dp(24), dp(32), dp(24)) },
                )
                overlayBar = this
            }
        }
        buttons.forEachIndexed { index, button ->
            bar.addView(
                button,
                index,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginEnd = dp(8)
                },
            )
        }
    }

    private fun pillText(label: String, size: Float = 16f) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(8), dp(16), dp(8))
        isFocusable = true
        isClickable = true
        background = pillBackground()
    }

    private fun iconButton(icon: Int, description: String, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        setColorFilter(Color.WHITE)
        contentDescription = description
        setPadding(dp(12), dp(8), dp(12), dp(8))
        isFocusable = true
        isClickable = true
        background = pillBackground()
        setOnClickListener { onClick() }
    }

    /** Continue la vidéo dans le lecteur externe choisi (VLC…), là où elle en est. */
    private fun openInExternalPlayer() {
        val preferred = ExternalPlayers.chosenPackage(this, app.settings.preferences.externalPlayer)
        if (preferred == null && ExternalPlayers.installed(this).isEmpty()) {
            showInfo("Aucun lecteur externe installé.\nInstallez VLC depuis Paramètres → Lecteur vidéo.", 5_000)
            return
        }
        if (castActive) cast?.stop()
        saveProgress()
        exoPlayer?.stop()
        PlayerQueue.startFromBeginning = false
        startActivity(Intent(this, ExternalPlayerActivity::class.java))
        finish()
    }

    // ------------------------------------------------------------------ Verrouillage de l'écran

    private fun buildUnlockButton(): View {
        unlockButton = pillText("Déverrouiller", 18f).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_lock, 0, 0, 0)
            compoundDrawablePadding = dp(10)
            setPadding(dp(20), dp(14), dp(24), dp(14))
            contentDescription = "Déverrouiller l'écran"
            visibility = View.GONE
            setOnClickListener { unlock() }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL or Gravity.START,
            ).apply { setMargins(dp(40), 0, 0, 0) }
        }
        return unlockButton
    }

    /** Verrouille l'écran : plus aucun appui n'agit sur le lecteur. */
    private fun lock() {
        locked = true
        playerView.hideController()
        playerView.useController = false
        overlayBar?.visibility = View.GONE
        showInfo("Écran verrouillé · touchez l'écran puis le cadenas pour déverrouiller", 3_000)
        showUnlockButton()
    }

    private fun unlock() {
        locked = false
        handler.removeCallbacks(hideUnlock)
        unlockButton.visibility = View.GONE
        if (!castActive) {
            playerView.useController = true
            playerView.showController()
        }
        showInfo("Écran déverrouillé", 1_500)
    }

    /** Affiche le bouton « Déverrouiller » quelques secondes. */
    private fun showUnlockButton() {
        unlockButton.visibility = View.VISIBLE
        unlockButton.requestFocus()
        handler.removeCallbacks(hideUnlock)
        handler.postDelayed(hideUnlock, 3_000)
    }

    /** Écran verrouillé : seuls le volume et le bouton « Déverrouiller » fonctionnent. */
    private fun handleLockedKey(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE ->
                return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                event.keyCode == KeyEvent.KEYCODE_ENTER ||
                event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (ok && unlockButton.isShown) {
                consumedKeyCode = event.keyCode
                unlock()
            } else {
                showUnlockButton()
            }
        }
        return true
    }

    private fun isInside(view: View, event: MotionEvent): Boolean {
        val bounds = Rect()
        return view.getGlobalVisibleRect(bounds) && bounds.contains(event.x.toInt(), event.y.toInt())
    }

    // ------------------------------------------------------------------ Chromecast

    private val castListener = object : CastSupport.Listener {
        override fun onCastConnected() {
            if (castActive) {
                updateCastOverlay()
                return
            }
            val item = current ?: return
            val position = if (item.isLive) 0L else exoPlayer?.currentPosition ?: 0L
            saveProgress()
            enterCastMode()
            play(PlayerQueue.index, firstStart = true, startAt = position)
        }

        override fun onCastEnding() {
            if (!castActive) return
            saveProgress()
            castStopPosition = cast?.positionMs
        }

        override fun onCastDisconnected() {
            if (!castActive) return
            castActive = false
            castMessage = null
            updateCastOverlay()
            if (!locked) playerView.useController = true
            // Reprise sur cet appareil, là où la TV s'est arrêtée.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                showInfo("Diffusion terminée : lecture sur cet appareil.", 3_000)
                play(PlayerQueue.index, firstStart = true, startAt = castStopPosition)
            } else {
                restartLocalOnStart = true
            }
        }

        override fun onCastStatusChanged() = updateCastOverlay()

        override fun onCastItemEnded() {
            val item = current ?: return
            if (!item.isLive && prefs.autoNext && PlayerQueue.index < items.lastIndex) {
                play(PlayerQueue.index + 1)
            } else {
                updateCastOverlay()
            }
        }

        override fun onCastMessage(message: String) {
            if (castActive) {
                castMessage = message
                updateCastOverlay()
            } else {
                showInfo(message, 4_000)
            }
        }
    }

    /** La vidéo est lue sur la TV : le lecteur de l'appareil s'arrête (une seule connexion au serveur). */
    private fun enterCastMode() {
        castActive = true
        castMessage = null
        handler.removeCallbacks(retryRunnable)
        playerView.hideController()
        playerView.useController = false
        exoPlayer?.let {
            it.playWhenReady = false
            it.stop()
        }
        updateCastOverlay()
    }

    private fun buildCastOverlay(): View {
        fun label(size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply {
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
        fun wrap(top: Int = 0) = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = top }

        castDeviceView = label(22f, bold = true)
        castTitleView = label(18f)
        castStatusView = label(15f, color = 0xFFCAD2DC.toInt())
        castPrevious = pillText("◀  Précédent").apply { setOnClickListener { stepItem(-1) } }
        castPlayPause = pillText("Pause").apply { setOnClickListener { cast?.togglePause() } }
        castNext = pillText("Suivant  ▶").apply { setOnClickListener { stepItem(+1) } }
        val stop = pillText("Arrêter la diffusion").apply { setOnClickListener { cast?.stop() } }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            listOf(castPrevious, castPlayPause, castNext, stop).forEach { button ->
                addView(
                    button,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { setMargins(dp(6), 0, dp(6), 0) },
                )
            }
        }
        castOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xF20B1020.toInt())
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
            isClickable = true // les appuis ne passent pas au lecteur en dessous
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_cast_connected)
                    setColorFilter(0xFF7AA5FF.toInt())
                },
                LinearLayout.LayoutParams(dp(64), dp(64)),
            )
            addView(castDeviceView, wrap(dp(12)))
            addView(castTitleView, wrap(dp(8)))
            addView(castStatusView, wrap(dp(6)))
            addView(buttons, wrap(dp(20)))
            addView(
                label(14f, color = 0xFFCAD2DC.toInt()).apply {
                    text = "Vous pouvez quitter le lecteur : la diffusion continue sur la TV."
                },
                wrap(dp(18)),
            )
        }
        return castOverlay
    }

    private fun updateCastOverlay() {
        val support = cast ?: return
        castOverlay.visibility = if (castActive) View.VISIBLE else View.GONE
        if (!castActive) return
        val item = current
        castDeviceView.text = "Diffusion sur « ${support.deviceName} »"
        castTitleView.text = when {
            item == null -> ""
            item.isLive -> listOfNotNull(item.subtitle, item.title).joinToString("   ")
            else -> listOfNotNull(item.title, item.subtitle).joinToString("\n")
        }
        castStatusView.text = castMessage ?: when {
            support.isBuffering -> "Chargement…"
            support.isPlaying -> "Lecture en cours"
            else -> "En pause"
        }
        castPlayPause.text = if (support.isPlaying) "Pause" else "Lecture"
        val several = items.size > 1
        castPrevious.visibility = if (several) View.VISIBLE else View.GONE
        castNext.visibility = if (several) View.VISIBLE else View.GONE
    }

    /** Élément précédent / suivant (chaîne ou épisode). */
    private fun stepItem(delta: Int) {
        val item = current ?: return
        val target = PlayerQueue.index + delta
        when {
            item.isLive && items.size > 1 -> play(target.mod(items.size))
            target in items.indices -> play(target)
        }
    }

    private fun pillBackground(): StateListDrawable {
        fun pill(fill: Int, stroke: Int) = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(fill)
            setStroke(dp(2), stroke)
        }
        val highlighted = pill(0xFF2563EB.toInt(), Color.WHITE)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), highlighted)
            addState(intArrayOf(android.R.attr.state_pressed), highlighted)
            addState(intArrayOf(), pill(0x99000000.toInt(), 0x66FFFFFF))
        }
    }

    /** Passe au format suivant (Original → Étiré → Zoom → 16:9 → 4:3). */
    private fun cycleAspect() {
        val modes = AspectMode.entries
        setAspect(modes[(aspect.ordinal + 1) % modes.size])
    }

    /** Applique et mémorise le format de l'image. */
    private fun setAspect(mode: AspectMode) {
        aspect = mode
        app.settings.preferences = app.settings.preferences.copy(aspect = mode)
        applyAspect()
        showInfo("Format de l'image : ${mode.label}", 2_500)
    }

    /**
     * La vidéo occupe tout l'écran (encoche comprise), mais les commandes et
     * les infos restent hors de l'encoche pour rester visibles.
     */
    private fun keepControlsOutOfCutout(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val cut = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            playerView.findViewById<View>(androidx.media3.ui.R.id.exo_controller)
                ?.setPadding(cut.left, cut.top, cut.right, cut.bottom)
            (infoView.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.setMargins(dp(32) + cut.left, dp(24) + cut.top, dp(32) + cut.right, dp(24))
                infoView.layoutParams = it
            }
            overlayBar?.let { bar ->
                (bar.layoutParams as? FrameLayout.LayoutParams)?.let {
                    it.setMargins(dp(24), dp(24) + cut.top, dp(32) + cut.right, dp(24))
                    bar.layoutParams = it
                }
            }
            (unlockButton.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.setMargins(dp(40) + cut.left, 0, 0, 0)
                unlockButton.layoutParams = it
            }
            castOverlay.setPadding(dp(24) + cut.left, dp(24) + cut.top, dp(24) + cut.right, dp(24) + cut.bottom)
            insets
        }
    }

    // ------------------------------------------------------------------ Zoom à deux doigts (téléphone)

    private var pinching = false
    private var pinchScale = 1f

    private val pinchDetector by lazy {
        ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    pinching = true
                    pinchScale = 1f
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    pinchScale *= detector.scaleFactor
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    when {
                        pinchScale > 1.15f && aspect != AspectMode.ZOOM -> setAspect(AspectMode.ZOOM)
                        pinchScale < 0.87f && aspect != AspectMode.FIT -> setAspect(AspectMode.FIT)
                    }
                }
            },
        ).apply { isQuickScaleEnabled = false } // pas de zoom par double appui
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (locked) {
            // Écran verrouillé : un appui fait apparaître le bouton « Déverrouiller »,
            // qui est le seul à réagir.
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                lockGestureOnButton = unlockButton.isShown && isInside(unlockButton, event)
                showUnlockButton()
            }
            return if (lockGestureOnButton) super.dispatchTouchEvent(event) else true
        }
        if (exoPlayer == null || castActive) return super.dispatchTouchEvent(event)
        pinchDetector.onTouchEvent(event)
        if (!pinching) return super.dispatchTouchEvent(event)
        // Pendant le geste, les commandes ne doivent pas s'afficher ou se masquer.
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pinching = false
        }
        return true
    }

    private fun applyAspect() {
        aspectButton?.text = "Format : ${aspect.shortLabel}"
        playerView.resizeMode = when (aspect) {
            AspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            AspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val frame = playerView.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame) ?: return
        val ratio = when (aspect) {
            AspectMode.RATIO_16_9 -> 16f / 9f
            AspectMode.RATIO_4_3 -> 4f / 3f
            else -> videoAspectRatio()
        }
        if (ratio > 0f) frame.setAspectRatio(ratio)
    }

    /** Proportions réelles de la vidéo (0 si encore inconnues). */
    private fun videoAspectRatio(): Float {
        val size = exoPlayer?.videoSize ?: return 0f
        if (size.width == 0 || size.height == 0) return 0f
        return size.width * size.pixelWidthHeightRatio / size.height
    }

    private fun buildPlayer(): ExoPlayer {
        val httpClient = app.repository.client.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(Repository.USER_AGENT)
        val extractors = DefaultExtractorsFactory()
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
            .setConstantBitrateSeekingEnabled(true)

        val (minBuffer, maxBuffer, startBuffer, rebuffer) = when (prefs.buffer) {
            BufferSize.LOW -> listOf(5_000, 20_000, 1_000, 2_000)
            BufferSize.NORMAL -> listOf(15_000, 50_000, 2_500, 5_000)
            BufferSize.HIGH -> listOf(30_000, 120_000, 5_000, 10_000)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuffer, maxBuffer, startBuffer, rebuffer)
            .build()

        // Décodeurs de l'appareil en priorité, FFmpeg en secours pour les formats audio non pris en charge.
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractors))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val trackParams = player.trackSelectionParameters.buildUpon()
        prefs.audioLanguage.code?.let { trackParams.setPreferredAudioLanguage(it) }
        if (prefs.subtitles) {
            trackParams.setPreferredTextLanguage(prefs.audioLanguage.code ?: Locale.getDefault().language)
            trackParams.setSelectUndeterminedTextLanguage(true)
        }
        player.trackSelectionParameters = trackParams.build()
        player.addListener(listener)
        return player
    }

    /** Lance l'élément [index] de la file de lecture. */
    private fun play(index: Int, firstStart: Boolean = false, startAt: Long? = null) {
        val player = exoPlayer ?: return
        if (!firstStart) saveProgress()
        handler.removeCallbacks(retryRunnable)
        retryCount = 0
        PlayerQueue.index = index
        val item = items[index]

        val fromBeginning = firstStart && PlayerQueue.startFromBeginning
        PlayerQueue.startFromBeginning = false
        val resumeAt = startAt?.takeIf { !item.isLive && it > 0 } ?: if (!item.isLive && prefs.resume && !fromBeginning) {
            item.progressKey?.let { app.progress.resumePosition(it) }
        } else {
            null
        }

        if (castActive) {
            // Diffusion en cours : la vidéo est envoyée au Chromecast.
            castMessage = null
            cast?.load(item, resumeAt ?: 0L)
            updateCastOverlay()
            epgText = null
            epgJob?.cancel()
            showInfo(infoText(item, resumeAt))
            if (item.isLive) loadEpg(item)
            return
        }

        val mediaItem = mediaItemFor(item)
        if (resumeAt != null) player.setMediaItem(mediaItem, resumeAt) else player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true

        playerView.setShowRewindButton(!item.isLive)
        playerView.setShowFastForwardButton(!item.isLive)
        playerView.setShowPreviousButton(items.size > 1 || !item.isLive)
        playerView.setShowNextButton(items.size > 1)

        epgText = null
        epgJob?.cancel()
        showInfo(infoText(item, resumeAt))
        if (item.isLive) loadEpg(item)
    }

    private fun mediaItemFor(item: PlayItem): MediaItem = MediaItem.Builder()
        .setUri(item.url)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(item.title).setSubtitle(item.subtitle).build(),
        )
        .apply {
            if (item.url.endsWith(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        .build()

    /** Relance le flux après une coupure (le direct repart au moment présent). */
    private fun reconnect() {
        val player = exoPlayer ?: return
        val item = current ?: return
        if (item.isLive) {
            player.setMediaItem(mediaItemFor(item))
        }
        player.prepare()
        player.play()
    }

    private fun onItemEnded() {
        val item = current ?: return
        if (item.isLive) {
            // Un flux direct ne devrait jamais se terminer : on se reconnecte.
            showInfo("Flux interrompu, reconnexion…")
            handler.postDelayed(retryRunnable, 1_000)
            return
        }
        saveProgress()
        if (prefs.autoNext && PlayerQueue.index < items.lastIndex) {
            play(PlayerQueue.index + 1)
        } else {
            finish()
        }
    }

    private fun handleError(error: PlaybackException) {
        val player = exoPlayer ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        if (retryCount < MAX_RETRIES) {
            retryCount++
            showInfo("Problème de lecture, nouvelle tentative ($retryCount/$MAX_RETRIES)…")
            handler.removeCallbacks(retryRunnable)
            handler.postDelayed(retryRunnable, 1_500L * retryCount)
        } else {
            showInfo("Lecture impossible.\n${describe(error)}", 10_000)
        }
    }

    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "Le serveur refuse le flux (abonnement, ou nombre maximal de connexions atteint)."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Connexion au serveur impossible. Vérifiez votre connexion Internet."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            "Format non pris en charge. Essayez le format HLS ou un lecteur externe (Paramètres)."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            "Cet appareil ne sait pas décoder cette vidéo. Essayez un lecteur externe comme VLC (Paramètres)."
        else -> error.errorCodeName
    }

    private fun loadEpg(item: PlayItem) {
        epgJob = lifecycleScope.launch {
            val entries = try {
                app.repository.shortEpg(item.streamId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (current != item || entries.isEmpty()) return@launch
            val now = System.currentTimeMillis() / 1000
            val onNow = entries.firstOrNull { now >= it.start && now < it.end }
            val next = entries.firstOrNull { it.start >= (onNow?.end ?: now) }
            val text = buildString {
                if (onNow != null) append("Maintenant : ${onNow.title} (${hour(onNow.start)} – ${hour(onNow.end)})")
                if (next != null) {
                    if (isNotEmpty()) append('\n')
                    append("Ensuite : ${next.title} (${hour(next.start)})")
                }
            }
            epgText = text.ifEmpty { null }
            if (infoView.visibility == View.VISIBLE) showInfo(infoText(item, null))
        }
    }

    private fun infoText(item: PlayItem, resumeAt: Long?): String = buildString {
        if (item.isLive) {
            item.subtitle?.let { append(it).append("   ") }
            append(item.title)
        } else {
            append(item.title)
            item.subtitle?.let { append('\n').append(it) }
        }
        if (resumeAt != null) append("\nReprise à ").append(formatTime(resumeAt))
        if (item.isLive) epgText?.let { append('\n').append(it) }
    }

    private fun showInfo(text: String, durationMs: Long = 5_000) {
        infoView.text = text
        infoView.visibility = View.VISIBLE
        handler.removeCallbacks(hideInfo)
        handler.postDelayed(hideInfo, durationMs)
    }

    // ------------------------------------------------------------------ Télécommande

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (castActive && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            // Volume de la TV pendant la diffusion.
            if (event.action == KeyEvent.ACTION_DOWN) cast?.changeVolume(code == KeyEvent.KEYCODE_VOLUME_UP)
            return true
        }
        if (locked) return handleLockedKey(event)
        val item = current
        if (item != null && exoPlayer != null) {
            if (event.action == KeyEvent.ACTION_UP && event.keyCode == consumedKeyCode) {
                consumedKeyCode = KeyEvent.KEYCODE_UNKNOWN
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && handleKey(event.keyCode, item)) {
                consumedKeyCode = event.keyCode
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleKey(keyCode: Int, item: PlayItem): Boolean {
        val controlsVisible = playerView.isControllerFullyVisible
        return when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> zap(+1)
            KeyEvent.KEYCODE_CHANNEL_DOWN -> zap(-1)
            KeyEvent.KEYCODE_DPAD_UP -> item.isLive && !controlsVisible && zap(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> item.isLive && !controlsVisible && zap(+1)
            KeyEvent.KEYCODE_DPAD_LEFT -> !item.isLive && !controlsVisible && seekBy(-SEEK_STEP_MS)
            KeyEvent.KEYCODE_DPAD_RIGHT -> !item.isLive && !controlsVisible && seekBy(SEEK_STEP_MS)
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE -> {
                showInfo(infoText(item, null))
                true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TV_ZOOM_MODE -> {
                cycleAspect()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (castActive) cast?.togglePause()
                castActive
            }
            else -> false
        }
    }

    /** Change de chaîne ; la lecture démarre quand on arrête d'appuyer. */
    private fun zap(delta: Int): Boolean {
        if (items.size < 2) return false
        val base = if (pendingIndex >= 0) pendingIndex else PlayerQueue.index
        pendingIndex = (base + delta).mod(items.size)
        val target = items[pendingIndex]
        showInfo(listOfNotNull(target.subtitle, target.title).joinToString("   "), 2_000)
        handler.removeCallbacks(zapRunnable)
        handler.postDelayed(zapRunnable, ZAP_DELAY_MS)
        return true
    }

    private fun seekBy(deltaMs: Long): Boolean {
        if (castActive) {
            val support = cast ?: return false
            val duration = support.durationMs
            val target = ((support.positionMs ?: 0L) + deltaMs).coerceIn(0L, duration ?: Long.MAX_VALUE)
            support.seekTo(target)
            val sign = if (deltaMs > 0) "+" else "−"
            showInfo("$sign${abs(deltaMs) / 1000} s   ${formatTime(target)}${duration?.let { " / ${formatTime(it)}" } ?: ""}", 1_500)
            return true
        }
        val player = exoPlayer ?: return false
        if (!player.isCurrentMediaItemSeekable) return false
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration ?: Long.MAX_VALUE)
        player.seekTo(target)
        val sign = if (deltaMs > 0) "+" else "−"
        val total = duration?.let { " / ${formatTime(it)}" } ?: ""
        showInfo("$sign${abs(deltaMs) / 1000} s   ${formatTime(target)}$total", 1_500)
        return true
    }

    // ------------------------------------------------------------------ Cycle de vie

    override fun onStart() {
        super.onStart()
        if (restartLocalOnStart) {
            // La diffusion s'est arrêtée pendant que l'application était en arrière-plan.
            restartLocalOnStart = false
            resumeOnStart = false
            play(PlayerQueue.index, firstStart = true, startAt = castStopPosition)
            return
        }
        if (castActive) return
        if (resumeOnStart) {
            resumeOnStart = false
            exoPlayer?.let { player ->
                if (current?.isLive == true) {
                    player.seekToDefaultPosition()
                    player.prepare()
                }
                player.play()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val player = exoPlayer ?: return
        saveProgress()
        if (castActive) return // la TV continue la lecture
        resumeOnStart = player.playWhenReady
        if (current?.isLive == true) player.stop() else player.pause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        saveProgress()
        cast?.release()
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    private fun saveProgress() {
        val key = current?.progressKey ?: return
        val position: Long
        val duration: Long
        if (castActive) {
            position = cast?.positionMs ?: return
            duration = cast?.durationMs ?: return
        } else {
            val player = exoPlayer ?: return
            position = player.currentPosition
            duration = player.duration
        }
        if (duration == C.TIME_UNSET || duration <= 0) return
        app.progress.save(key, position, duration)
    }

    private fun hideSystemBars(view: View) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, view).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun hour(epochSeconds: Long): String =
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(epochSeconds * 1000))

    private fun formatTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    /**
     * Rend les boutons « précédent / suivant » des commandes actifs :
     * chaîne précédente/suivante en direct, épisode précédent/suivant pour les séries.
     */
    private inner class QueuePlayer(player: Player) : ForwardingPlayer(player) {

        private fun hasNextItem(): Boolean {
            val item = current ?: return false
            return if (item.isLive) items.size > 1 else PlayerQueue.index < items.lastIndex
        }

        private fun hasPreviousItem(): Boolean {
            val item = current ?: return false
            return if (item.isLive) items.size > 1 else PlayerQueue.index > 0
        }

        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().buildUpon()
                .addIf(Player.COMMAND_SEEK_TO_NEXT, hasNextItem())
                .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, hasNextItem())
                .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, hasPreviousItem())
                .addIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, hasPreviousItem())
                .build()

        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ->
                hasNextItem() || super.isCommandAvailable(command)
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                hasPreviousItem() || super.isCommandAvailable(command)
            else -> super.isCommandAvailable(command)
        }

        override fun seekToNext() {
            if (hasNextItem()) this@PlayerActivity.play((PlayerQueue.index + 1).mod(items.size)) else super.seekToNext()
        }

        override fun seekToNextMediaItem() = seekToNext()

        override fun seekToPrevious() {
            val item = current
            when {
                item != null && !item.isLive && currentPosition > 5_000 -> seekTo(0L)
                hasPreviousItem() -> this@PlayerActivity.play((PlayerQueue.index - 1).mod(items.size))
                else -> super.seekToPrevious()
            }
        }

        override fun seekToPreviousMediaItem() = seekToPrevious()
    }

    private companion object {
        const val MAX_RETRIES = 3
        const val SEEK_STEP_MS = 10_000L
        const val ZAP_DELAY_MS = 600L
    }
}
