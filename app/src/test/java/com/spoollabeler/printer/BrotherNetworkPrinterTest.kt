package com.spoollabeler.printer

import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class BrotherNetworkPrinterTest {
    private val settings = PrinterSettings("127.0.0.1")
    private val pixels = IntArray(BrotherRaster.PRINT_WIDTH * BrotherRaster.PRINT_HEIGHT) { -1 }

    @Test fun connectionTestOnlySendsStatusRequestAndHandlesFragmentedReply() {
        withServer({ socket ->
            assertArrayEquals(BrotherRaster.statusRequest, socket.getInputStream().readNBytes(3))
            val packet = statusPacket()
            socket.getOutputStream().write(packet, 0, 7)
            socket.getOutputStream().write(packet, 7, 25)
            assertEquals(-1, socket.getInputStream().read())
        }) { printer ->
            val message = printer.testConnection(settings)
            assertTrue(message.contains("QL-810W responded"))
            assertTrue(message.contains("No label was printed"))
        }
    }

    @Test fun printSendsExactlyOneJobAndWaitsForCompletion() {
        withServer({ socket ->
            assertArrayEquals(BrotherRaster.statusRequest, socket.getInputStream().readNBytes(3))
            socket.getOutputStream().write(statusPacket())
            val received = socket.getInputStream().readBytes()
            assertArrayEquals(BrotherRaster.encode(pixels, settings.paper), received)
            socket.getOutputStream().write(statusPacket(6).also { it[19] = 1 })
            socket.getOutputStream().write(statusPacket(1))
        }) { printer ->
            assertTrue(printer.print(settings, pixels).contains("reported print completion"))
        }
    }

    @Test fun connectionWithoutStatusIsExplicitlyUnverifiedAndDoesNotPrint() {
        withServer({ socket ->
            assertArrayEquals(BrotherRaster.statusRequest, socket.getInputStream().readNBytes(3))
            assertEquals(-1, socket.getInputStream().read())
        }) { printer ->
            val message = printer.testConnection(settings)
            assertTrue(message.contains("not verified"))
            assertTrue(message.contains("No label was printed"))
        }
    }

    @Test fun malformedStatusFailsWithoutPrinting() {
        withServer({ socket ->
            socket.getInputStream().readNBytes(3)
            socket.getOutputStream().write(ByteArray(32))
            assertEquals(-1, socket.getInputStream().read())
        }) { printer ->
            assertTrue(runCatching { printer.print(settings, pixels) }.exceptionOrNull()!!.message!!.contains("valid QL-810W"))
        }
    }

    @Test fun wrongMediaStopsBeforeSendingAnyPrintCommands() {
        withServer({ socket ->
            socket.getInputStream().readNBytes(3)
            socket.getOutputStream().write(statusPacket().also { it[10] = 29 })
            assertEquals(-1, socket.getInputStream().read())
        }) { printer ->
            assertTrue(runCatching { printer.print(settings, pixels) }.exceptionOrNull()!!.message!!.contains("does not match"))
        }
    }

    @Test fun disconnectAfterJobReportsUncertainOutcomeWithoutRetry() {
        withServer({ socket ->
            socket.getInputStream().readNBytes(3)
            socket.getOutputStream().write(statusPacket())
            assertArrayEquals(BrotherRaster.encode(pixels, settings.paper), socket.getInputStream().readBytes())
        }) { printer ->
            val result = runCatching { printer.print(settings, pixels) }
            assertTrue(result.exceptionOrNull()!!.message!!.contains("Printing may have started"))
        }
    }

    @Test fun unavailablePortHasActionableErrorBeforePrinting() {
        val port = ServerSocket(0).use { it.localPort }
        val printer = BrotherNetworkPrinter(port = port, connectTimeoutMs = 1000)
        val failure = runCatching { printer.print(settings, pixels) }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure!!.message!!.contains("refused the connection or is unavailable"))
        assertTrue(failure.message!!.contains("No label was sent"))
        assertTrue(failure.cause is java.net.ConnectException)
    }

    private fun withServer(serverAction: (Socket) -> Unit, clientAction: (BrotherNetworkPrinter) -> Unit) {
        val executor = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0).use { server ->
                server.soTimeout = 3000
                val task = executor.submit { server.accept().use { socket ->
                    socket.soTimeout = 3000
                    serverAction(socket)
                } }
                clientAction(BrotherNetworkPrinter(port = server.localPort, statusTimeoutMs = 1000, completionTimeoutMs = 2000))
                task.get(5, TimeUnit.SECONDS)
            }
        } finally { executor.shutdownNow() }
    }
}
