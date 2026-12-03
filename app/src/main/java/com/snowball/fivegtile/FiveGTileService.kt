package com.snowball.fivegtile

import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.telephony.SubscriptionManager
import com.topjohnwu.superuser.Shell

class FiveGTileService : TileService() {

    private val handler = Handler(Looper.getMainLooper())
    private var isSwitching = false

    override fun onStartListening() {
        super.onStartListening()
        if (!isSwitching) {
            refreshState(getTargetSlot())
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        isSwitching = false
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (isSwitching) return
        isSwitching = true

        ensureFreshShellIfNotRoot()
        val slot = getTargetSlot()
        Shell.cmd("cmd phone get-allowed-network-types-for-users -s $slot").submit { readResult ->
            if (!Shell.getShell().isRoot) {
                renderUnavailable("No Root")
                isSwitching = false
                return@submit
            }
            val currentMask = if (readResult.isSuccess) parseMask(readResult.out) else null
            if (currentMask == null) {
                renderUnavailable("SIM${slot + 1} · Error")
                isSwitching = false
                return@submit
            }

            val nextMask = currentMask xor NR_BIT
            val nextBinary = nextMask.toString(2).padStart(MASK_BITS, '0')
            val target5G = (nextMask and NR_BIT) != 0

            Shell.cmd("cmd phone set-allowed-network-types-for-users -s $slot $nextBinary").submit { writeResult ->
                if (!writeResult.isSuccess) {
                    refreshState(slot) { isSwitching = false }
                    return@submit
                }
                qsTile?.apply {
                    state = if (target5G) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    subtitle = "SIM${slot + 1} · ${if (target5G) "5G" else "4G"}"
                    updateTile()
                }
                handler.postDelayed({ refreshState(slot) { isSwitching = false } }, READBACK_DELAY_MS)
            }
        }
    }

    private fun getTargetSlot(): Int {
        val subId = SubscriptionManager.getDefaultDataSubscriptionId()
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return 0
        val slot = SubscriptionManager.getSlotIndex(subId)
        return if (slot >= 0) slot else 0
    }

    private fun ensureFreshShellIfNotRoot() {
        val cached = Shell.getCachedShell()
        if (cached != null && !cached.isRoot) {
            cached.close()
        }
    }

    private fun refreshState(slot: Int, onDone: (() -> Unit)? = null) {
        ensureFreshShellIfNotRoot()
        Shell.cmd("cmd phone get-allowed-network-types-for-users -s $slot").submit { result ->
            if (!Shell.getShell().isRoot) {
                renderUnavailable("No Root")
            } else {
                val mask = if (result.isSuccess) parseMask(result.out) else null
                if (mask == null) {
                    renderUnavailable("SIM${slot + 1} · Error")
                } else {
                    val is5G = (mask and NR_BIT) != 0
                    qsTile?.apply {
                        state = if (is5G) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                        subtitle = "SIM${slot + 1} · ${if (is5G) "5G" else "4G"}"
                        updateTile()
                    }
                }
            }
            onDone?.invoke()
        }
    }

    private fun renderUnavailable(reason: String) {
        qsTile?.apply {
            state = Tile.STATE_UNAVAILABLE
            subtitle = reason
            updateTile()
        }
    }

    private fun parseMask(lines: List<String>): Int? {
        val text = lines.joinToString("").trim()
        if (text.isEmpty()) return null
        if (text.all { it == '0' || it == '1' }) return text.toIntOrNull(2)
        text.toIntOrNull()?.let { return it }

        var mask = 0
        var matched = false
        for (token in text.split('|')) {
            val bit = NETWORK_TYPE_BITS[token.trim().uppercase()] ?: continue
            mask = mask or (1 shl bit)
            matched = true
        }
        return if (matched) mask else null
    }

    companion object {
        private const val NR_BIT = 1 shl 19
        private const val MASK_BITS = 20
        private const val READBACK_DELAY_MS = 1500L

        private val NETWORK_TYPE_BITS = mapOf(
            "GPRS" to 0,
            "EDGE" to 1,
            "UMTS" to 2,
            "CDMA" to 3,
            "EVDO_0" to 4,
            "CDMA - EVDO REV. 0" to 4,
            "EVDO_A" to 5,
            "CDMA - EVDO REV. A" to 5,
            "1XRTT" to 6,
            "CDMA - 1XRTT" to 6,
            "HSDPA" to 7,
            "HSUPA" to 8,
            "HSPA" to 9,
            "IDEN" to 10,
            "EVDO_B" to 11,
            "CDMA - EVDO REV. B" to 11,
            "LTE" to 12,
            "EHRPD" to 13,
            "CDMA - EHRPD" to 13,
            "HSPA+" to 14,
            "HSPAP" to 14,
            "GSM" to 15,
            "TD_SCDMA" to 16,
            "IWLAN" to 17,
            "LTE_CA" to 18,
            "NR" to 19
        )
    }
}
