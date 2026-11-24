package com.shilapi.xcertplay.fyt

import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Phase-1 wireless CarPlay iAP2 over a transport other than Android [android.bluetooth.BluetoothSocket].
 */
interface WirelessBluetoothLinkProvider {
    fun isAvailable(): Boolean

    /** Head-unit Bluetooth MAC for IdentificationInformation and Bonjour TXT when Android's adapter lies. */
    fun localAddress(): String?

    fun bondedPhones(): List<Phone>

    fun openRfcomm(phone: Phone, serviceUuid: UUID): LinkStreams

    data class Phone(val address: String, val name: String?)

    data class LinkStreams(
        val input: InputStream,
        val output: OutputStream,
        val close: () -> Unit,
    )
}