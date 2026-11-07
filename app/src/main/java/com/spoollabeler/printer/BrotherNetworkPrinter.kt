package com.spoollabeler.printer

import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Timer
import java.util.TimerTask

class BrotherNetworkPrinter(
    private val port: Int = 9100,
    private val statusTimeoutMs: Int = 5000,
    private val completionTimeoutMs: Int = 30000,
    private val connectTimeoutMs: Int = 15000,
) {
    private fun connect(address: String): Socket {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(address, port), connectTimeoutMs)
            socket.soTimeout = statusTimeoutMs
            return socket
        } catch (failure: Exception) {
            socket.close()
            val message = when (failure) {
                is SocketTimeoutException -> "Timed out connecting to $address:$port after ${connectTimeoutMs / 1000} seconds. Check printer power and the phone’s Wi-Fi connection. No label was sent."
                is ConnectException -> "The printer port at $address:$port refused the connection or is unavailable. Wait a moment and check printer power and Wi-Fi before trying again. No label was sent."
                else -> "Could not connect to $address:$port. Check the address, printer power and the phone’s Wi-Fi connection. No label was sent. ${failure.message}"
            }
            throw IOException(message, failure)
        }
    }

    private fun withPrinter(address: String, action: (Socket) -> String): String {
        val timeout = Timer("printer-timeout", true)
        try {
            return connect(address).use { socket ->
                timeout.schedule(object : TimerTask() {
                    override fun run() { runCatching { socket.close() } }
                }, 60000)
                action(socket)
            }
        } finally { timeout.cancel() }
    }

    private fun readStatus(socket: Socket): PrinterStatus {
        val packet = ByteArray(32)
        var offset = 0
        while (offset < packet.size) {
            val count = try {
                socket.getInputStream().read(packet, offset, packet.size - offset)
            } catch (failure: SocketTimeoutException) {
                if (offset > 0) throw IOException("Incomplete printer status response.", failure)
                throw failure
            }
            if (count < 0) throw EOFException("Printer closed the connection before returning status.")
            offset += count
        }
        return BrotherRaster.parseStatus(packet)
    }

    fun testConnection(settings: PrinterSettings): String {
        val address = settings.validatedAddress()
        return withPrinter(address) { socket ->
            socket.getOutputStream().write(BrotherRaster.statusRequest)
            val status = try { readStatus(socket) } catch (_: SocketTimeoutException) { null }
            if (status == null) {
                "Connected to $address:$port. No printer status returned; model, paper and readiness are not verified. No label was printed."
            } else {
                status.requireReady(settings.paper)
                "QL-810W responded at $address. Loaded media matches the selected size/type. No label was printed; black/red roll identity still needs a visual check."
            }
        }
    }

    fun print(settings: PrinterSettings, pixels: IntArray): String {
        val address = settings.validatedAddress()
        val data = BrotherRaster.encode(pixels, settings.paper)
        return withPrinter(address) { socket ->
            socket.getOutputStream().write(BrotherRaster.statusRequest)
            val status = try { readStatus(socket) } catch (_: SocketTimeoutException) { null }
            status?.requireReady(settings.paper)
            socket.soTimeout = 1000
            try {
                socket.getOutputStream().write(data)
                socket.getOutputStream().flush()
                socket.shutdownOutput()
                val deadline = System.nanoTime() + completionTimeoutMs * 1_000_000L
                while (System.nanoTime() < deadline) {
                    val response = try { readStatus(socket) } catch (_: SocketTimeoutException) { continue }
                    response.requireReady(checkIdle = false)
                    if (response.statusType == 1) {
                        return@withPrinter "Printer reported print completion at $address. Check the label and cut before printing again."
                    }
                }
                "One label was sent to $address, but completion was not confirmed. Check the printer before retrying; another tap may print a duplicate."
            } catch (failure: Exception) {
                throw IllegalStateException("Printing may have started. Check the printer before retrying; no automatic retry was made. ${failure.message}", failure)
            }
        }
    }
}
