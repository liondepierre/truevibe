package com.local.truevibe

import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.local.truevibe.RingerMath.SilentDisplay

/**
 * Stock Pixel-style settings UI: one-tap Ring / Vibrate / DND selection, Quick Settings
 * tile addition, Sound settings shortcut, and optional launcher icon hiding.
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs by lazy { RingerController.prefs(this) }
    private val statusBarManager by lazy { getSystemService(StatusBarManager::class.java) }
    private val tileComponent by lazy { ComponentName(this, VibrateTileService::class.java) }
    private val tileIcon by lazy { Icon.createWithResource(this, R.drawable.ic_vibrate_tile) }
    private val tileLabel by lazy { getString(R.string.tile_label) }
    private val launcherAlias by lazy { ComponentName(this, "$packageName.LauncherAlias") }
    private lateinit var rootScroll: View
    private lateinit var ringerStatus: TextView
    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var modeDnd: View
    private lateinit var includeSilentSwitch: MaterialSwitch
    private lateinit var muteMediaSwitch: MaterialSwitch
    private lateinit var hideIconSwitch: MaterialSwitch

    private var awaitingPolicyGrant = false
    private var receiverRegistered = false
    private var lastThreeWay: Boolean? = null
    private var lastCheckedId: Int = Int.MIN_VALUE
    private var lastStatusRes: Int = 0

    private val ringerModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isInitialStickyBroadcast) refreshRinger()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        bindViews()
        applyEdgeToEdgeInsets()
        setupListeners()
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                ringerModeReceiver,
                STATE_FILTER,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (awaitingPolicyGrant) {
            awaitingPolicyGrant = false
            if (RingerController.hasPolicyAccess(this)) prefs.includeSilentMode = true
        }
        refreshRinger()
        val muteMedia = prefs.muteMediaWithVibrate
        if (muteMediaSwitch.isChecked != muteMedia) muteMediaSwitch.isChecked = muteMedia
        val hidden = isLauncherIconHidden()
        if (hideIconSwitch.isChecked != hidden) hideIconSwitch.isChecked = hidden
    }

    override fun onStop() {
        if (receiverRegistered) {
            receiverRegistered = false
            unregisterReceiver(ringerModeReceiver)
        }
        super.onStop()
    }

    private fun bindViews() {
        rootScroll = findViewById(R.id.rootScroll)
        ringerStatus = findViewById(R.id.ringerStatus)
        modeGroup = findViewById(R.id.ringerModeGroup)
        modeDnd = findViewById(R.id.modeDnd)
        includeSilentSwitch = findViewById(R.id.includeSilentSwitch)
        muteMediaSwitch = findViewById(R.id.muteMediaSwitch)
        hideIconSwitch = findViewById(R.id.hideIconSwitch)
    }

    private fun applyEdgeToEdgeInsets() {
        val container = findViewById<View>(R.id.contentContainer)
        val baseLeft = container.paddingLeft
        val baseTop = container.paddingTop
        val baseRight = container.paddingRight
        val baseBottom = container.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            container.updatePadding(
                left = baseLeft + bars.left,
                top = baseTop + bars.top,
                right = baseRight + bars.right,
                bottom = baseBottom + bars.bottom
            )
            insets
        }
    }

    private fun setupListeners() {
        findViewById<View>(R.id.modeRing).setOnClickListener { selectMode(RingerMath.MODE_NORMAL) }
        findViewById<View>(R.id.modeVibrate).setOnClickListener { selectMode(RingerMath.MODE_VIBRATE) }
        findViewById<View>(R.id.modeDnd).setOnClickListener { selectMode(RingerMath.MODE_SILENT) }

        findViewById<View>(R.id.includeSilentRow).setOnClickListener {
            if (RingerController.hasPolicyAccess(this)) {
                prefs.includeSilentMode = !prefs.includeSilentMode
                refreshRinger()
            } else {
                showPolicyAccessDialog()
            }
        }

        findViewById<View>(R.id.addTileRow).setOnClickListener {
            requestAddQuickSettingsTile()
        }

        findViewById<View>(R.id.soundSettingsRow).setOnClickListener {
            openSoundSettings()
        }

        findViewById<View>(R.id.muteMediaRow).setOnClickListener {
            val next = !prefs.muteMediaWithVibrate
            prefs.muteMediaWithVibrate = next
            if (!next) {
                prefs.clearSavedMediaVolume()
            }
            muteMediaSwitch.isChecked = next
        }

        findViewById<View>(R.id.hideIconRow).setOnClickListener {
            val nextHidden = !isLauncherIconHidden()
            setLauncherIconHidden(nextHidden)
            hideIconSwitch.isChecked = nextHidden
        }
    }

    /** Shows the choice instantly; the system change runs in the background, in tap order. */
    private fun selectMode(mode: Int) {
        // An app-requested Silent always enables DND, so show that immediately.
        showRinger(mode, if (RingerMath.isSilent(mode)) SilentDisplay.DND else null)
        RingerController.request(this, mode) { applied ->
            if (applied == null) {
                Snackbar.make(rootScroll, R.string.dnd_blocked_message, Snackbar.LENGTH_SHORT).show()
            }
            refreshRinger()
        }
    }

    private fun refreshRinger() {
        RingerController.withDisplayState(this) { mode, silent ->
            showRinger(mode, silent)
        }
    }

    private fun showRinger(mode: Int, silent: SilentDisplay?) {
        val threeWay = RingerController.canCycleSilent(this)
        if (lastThreeWay != threeWay) {
            lastThreeWay = threeWay
            modeDnd.isVisible = threeWay
            includeSilentSwitch.isChecked = threeWay
        }

        val checked = when {
            RingerMath.isVibrate(mode) -> R.id.modeVibrate
            silent == SilentDisplay.DND && threeWay -> R.id.modeDnd
            silent == null -> R.id.modeRing
            else -> View.NO_ID // True Silent or DND while the DND option is off: no button matches.
        }
        if (lastCheckedId != checked) {
            lastCheckedId = checked
            if (checked == View.NO_ID) modeGroup.clearChecked() else modeGroup.check(checked)
        }

        val statusRes = when (silent) {
            SilentDisplay.DND -> R.string.status_dnd
            SilentDisplay.SILENT -> R.string.status_silent
            SilentDisplay.UNKNOWN -> R.string.status_unknown
            null -> if (RingerMath.isVibrate(mode)) R.string.status_vibrate else R.string.status_ring
        }
        if (lastStatusRes != statusRes) {
            lastStatusRes = statusRes
            ringerStatus.setText(statusRes)
        }
    }

    private fun showPolicyAccessDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.policy_dialog_title)
            .setMessage(R.string.policy_dialog_message)
            .setNegativeButton(R.string.policy_dialog_cancel, null)
            .setPositiveButton(R.string.policy_dialog_open_settings) { _, _ ->
                awaitingPolicyGrant = true
                startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            .show()
    }

    private fun openSoundSettings() {
        val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun requestAddQuickSettingsTile() {
        val manager = statusBarManager ?: return
        manager.requestAddTileService(
            tileComponent,
            tileLabel,
            tileIcon,
            mainExecutor
        ) { resultCode ->
            val messageRes = when (resultCode) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                    R.string.add_tile_added
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    R.string.add_tile_already_added
                else -> R.string.add_tile_not_added
            }
            Snackbar.make(rootScroll, messageRes, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun isLauncherIconHidden(): Boolean {
        val state = packageManager.getComponentEnabledSetting(launcherAlias)
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    private fun setLauncherIconHidden(hidden: Boolean) {
        val newState = if (hidden) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        packageManager.setComponentEnabledSetting(
            launcherAlias,
            newState,
            PackageManager.DONT_KILL_APP
        )
    }

    private companion object {
        val STATE_FILTER = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply {
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
    }
}
