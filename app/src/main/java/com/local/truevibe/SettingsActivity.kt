package com.local.truevibe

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
import androidx.core.view.updatePadding
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar

/**
 * Stock Pixel-style settings UI matching TrueDim, providing a pill toggle,
 * one-tap Quick Settings tile addition, Sound settings shortcut, and
 * optional launcher icon hiding.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var audioManager: AudioManager
    private lateinit var prefs: VibePrefs
    private lateinit var rootScroll: View
    private lateinit var masterToggleCard: MaterialCardView
    private lateinit var masterToggleLabel: TextView
    private lateinit var masterToggleSubtitle: TextView
    private lateinit var masterSwitch: MaterialSwitch
    private lateinit var includeSilentSwitch: MaterialSwitch
    private lateinit var muteMediaSwitch: MaterialSwitch
    private lateinit var hideIconSwitch: MaterialSwitch

    private var awaitingPolicyGrant = false

    private val ringerModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) {
                refreshUi()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        audioManager = getSystemService(AudioManager::class.java)
        prefs = VibePrefs(this)
        bindViews()
        applyEdgeToEdgeInsets()
        setupListeners()
        refreshUi()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            ringerModeReceiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        if (awaitingPolicyGrant) {
            awaitingPolicyGrant = false
            if (RingerController.hasPolicyAccess(this)) {
                prefs.includeSilentMode = true
                VibrateTileService.requestUpdate(this)
            }
        }
        refreshUi()
    }

    override fun onStop() {
        try {
            unregisterReceiver(ringerModeReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
        super.onStop()
    }

    private fun bindViews() {
        rootScroll = findViewById(R.id.rootScroll)
        masterToggleCard = findViewById(R.id.masterToggleCard)
        masterToggleLabel = findViewById(R.id.masterToggleLabel)
        masterToggleSubtitle = findViewById(R.id.masterToggleSubtitle)
        masterSwitch = findViewById(R.id.masterSwitch)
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
        masterToggleCard.setOnClickListener {
            val nextMode = RingerMath.nextMode(
                currentMode = audioManager.ringerMode,
                includeSilent = RingerController.canCycleSilent(this)
            )
            try {
                RingerController.applyMode(this, nextMode)
                VibrateTileService.requestUpdate(this)
            } catch (_: SecurityException) {
                Snackbar.make(rootScroll, R.string.dnd_blocked_message, Snackbar.LENGTH_SHORT)
                    .show()
            }
            refreshUi()
        }

        findViewById<View>(R.id.includeSilentRow).setOnClickListener {
            if (prefs.includeSilentMode && RingerController.hasPolicyAccess(this)) {
                prefs.includeSilentMode = false
                VibrateTileService.requestUpdate(this)
                refreshUi()
            } else if (RingerController.hasPolicyAccess(this)) {
                prefs.includeSilentMode = true
                VibrateTileService.requestUpdate(this)
                refreshUi()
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

    private fun refreshUi() {
        val mode = audioManager.ringerMode
        val isVibrate = RingerMath.isVibrate(mode)
        val isSilent = RingerMath.isSilent(mode)
        val threeWayActive = RingerController.canCycleSilent(this)
        val isHighlighted = if (threeWayActive) isVibrate || isSilent else isVibrate

        masterSwitch.isChecked = isHighlighted
        masterToggleLabel.setText(
            if (threeWayActive) R.string.master_toggle_label_cycle else R.string.master_toggle_label
        )
        masterToggleSubtitle.setText(
            when {
                isVibrate -> R.string.status_vibrate
                isSilent -> if (threeWayActive) R.string.status_silent_active else R.string.status_silent
                else -> R.string.status_ring
            }
        )

        masterToggleCard.setCardBackgroundColor(
            MaterialColors.getColor(
                masterToggleCard,
                if (isHighlighted) {
                    com.google.android.material.R.attr.colorPrimaryContainer
                } else {
                    com.google.android.material.R.attr.colorSurfaceContainerHigh
                }
            )
        )
        val titleColor = MaterialColors.getColor(
            masterToggleLabel,
            if (isHighlighted) {
                com.google.android.material.R.attr.colorOnPrimaryContainer
            } else {
                com.google.android.material.R.attr.colorOnSurface
            }
        )
        val subtitleColor = MaterialColors.getColor(
            masterToggleSubtitle,
            if (isHighlighted) {
                com.google.android.material.R.attr.colorOnPrimaryContainer
            } else {
                com.google.android.material.R.attr.colorOnSurfaceVariant
            }
        )
        masterToggleLabel.setTextColor(titleColor)
        masterToggleSubtitle.setTextColor(subtitleColor)

        includeSilentSwitch.isChecked = threeWayActive
        muteMediaSwitch.isChecked = prefs.muteMediaWithVibrate
        hideIconSwitch.isChecked = isLauncherIconHidden()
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
