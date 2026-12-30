package com.azkar

import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.FileChannel
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermissions
import kotlin.concurrent.thread

internal fun startUnixInstance(
    directory: Path,
    hidden: Boolean,
    requestWindow: () -> Unit,
): Boolean {
    Files.createDirectories(
        directory,
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")),
    )
    val address = UnixDomainSocketAddress.of(directory.resolve("show.sock"))
    val file = FileChannel.open(directory.resolve("instance.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
    // Byte 0 serializes startup until the socket is listening. Byte 1 remains
    // locked for the owner's lifetime and is released by the OS even on a crash.
    var listening = false
    try {
        file.lock(0, 1, false).use {
            if (file.tryLock(1, 1, false) == null) {
                if (!hidden) SocketChannel.open(address).close()
                return false
            }
            Files.deleteIfExists(address.path)
            val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
            server.bind(address)
            thread(name = "Azkar window activation", isDaemon = true) {
                file.use {
                    server.use {
                        while (true) {
                            server.accept().close()
                            requestWindow()
                        }
                    }
                }
            }
            listening = true
            return true
        }
    } finally {
        if (!listening) file.close()
    }
}
