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

    private val prefs by lazy { VibePrefs(this) }
    private lateinit var rootScroll: View
    private lateinit var ringerStatus: TextView
    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var modeDnd: View
    private lateinit var includeSilentSwitch: MaterialSwitch
    private lateinit var muteMediaSwitch: MaterialSwitch
    private lateinit var hideIconSwitch: MaterialSwitch

    private var awaitingPolicyGrant = false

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
        ContextCompat.registerReceiver(
            this,
            ringerModeReceiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply {
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        if (awaitingPolicyGrant) {
            awaitingPolicyGrant = false
            if (RingerController.hasPolicyAccess(this)) prefs.includeSilentMode = true
        }
        refreshRinger()
        muteMediaSwitch.isChecked = prefs.muteMediaWithVibrate
        hideIconSwitch.isChecked = isLauncherIconHidden()
    }

    override fun onStop() {
        unregisterReceiver(ringerModeReceiver)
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
        listOf(
            R.id.modeRing to RingerMath.MODE_NORMAL,
            R.id.modeVibrate to RingerMath.MODE_VIBRATE,
            R.id.modeDnd to RingerMath.MODE_SILENT
        ).forEach { (id, mode) -> findViewById<View>(id).setOnClickListener { selectMode(mode) } }

        findViewById<View>(R.id.includeSilentRow).setOnClickListener {
            if (RingerController.hasPolicyAccess(this)) {
                prefs.includeSilentMode = !RingerController.canCycleSilent(this)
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

    private fun refreshRinger() = showRinger(RingerController.currentMode(this))

    private fun showRinger(
        mode: Int,
        silent: SilentDisplay? = if (RingerMath.isSilent(mode)) RingerController.silentDisplay(this) else null
    ) {
        val threeWay = RingerController.canCycleSilent(this)
        modeDnd.isVisible = threeWay
        includeSilentSwitch.isChecked = threeWay

        val checked = when {
            RingerMath.isVibrate(mode) -> R.id.modeVibrate
            silent == SilentDisplay.DND && threeWay -> R.id.modeDnd
            silent == null -> R.id.modeRing
            else -> View.NO_ID // True Silent or DND while the DND option is off: no button matches.
        }
        if (checked == View.NO_ID) modeGroup.clearChecked() else modeGroup.check(checked)

        ringerStatus.setText(
            when (silent) {
                SilentDisplay.DND -> R.string.status_dnd
                SilentDisplay.SILENT -> R.string.status_silent
                SilentDisplay.UNKNOWN -> R.string.status_unknown
                null -> if (RingerMath.isVibrate(mode)) R.string.status_vibrate else R.string.status_ring
            }
        )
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
        val statusBarManager = getSystemService(StatusBarManager::class.java) ?: return
        val componentName = ComponentName(this, VibrateTileService::class.java)
        val icon = Icon.createWithResource(this, R.drawable.ic_vibrate_tile)

        statusBarManager.requestAddTileService(
            componentName,
            getString(R.string.tile_label),
            icon,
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

    private fun launcherAliasComponent(): ComponentName {
        return ComponentName(this, "$packageName.LauncherAlias")
    }

    private fun isLauncherIconHidden(): Boolean {
        val state = packageManager.getComponentEnabledSetting(launcherAliasComponent())
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    private fun setLauncherIconHidden(hidden: Boolean) {
        val newState = if (hidden) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        packageManager.setComponentEnabledSetting(
            launcherAliasComponent(),
            newState,
            PackageManager.DONT_KILL_APP
        )
    }
}
