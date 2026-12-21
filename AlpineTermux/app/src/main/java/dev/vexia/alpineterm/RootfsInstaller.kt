package dev.vexia.alpineterm

import android.content.Context
import android.system.Os
import android.util.Log
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException

/**
 * Extracts `assets/alpine-rootfs.tar.gz` into `filesDir/rootfs` on first launch.
 *
 * - Linux symbolic links are recreated with [Os.symlink], hard links with [Os.link].
 * - Executable permission bits from the tarball are preserved with [File.setExecutable].
 * - `/etc/resolv.conf` is written with public resolvers so `apk update`
 *   and `apk add` work immediately inside the rootfs.
 */
object RootfsInstaller {

    private const val TAG = "RootfsInstaller"
    private const val ASSET_NAME = "alpine-rootfs.tar.gz"
    private const val MARKER_NAME = ".installed"
    private const val BUFFER_SIZE = 64 * 1024

    /** Root directory of the extracted Alpine environment. */
    fun rootfsDir(context: Context): File = File(context.filesDir, "rootfs")

    /** True when a complete extraction has already been performed. */
    fun isInstalled(context: Context): Boolean {
        val rootfs = rootfsDir(context)
        return File(rootfs, MARKER_NAME).isFile && File(rootfs, "bin/sh").exists()
    }

    /**
     * Blocking extraction — call from a background thread. Returns true on success.
     * [onStatus] is invoked with human-readable progress text.
     */
    fun install(context: Context, onStatus: (String) -> Unit = {}): Boolean {
        val rootfs = rootfsDir(context)
        return try {
            // Wipe any partial extraction from a previous failed attempt.
            if (rootfs.exists()) rootfs.deleteRecursively()
            if (!rootfs.mkdirs()) throw IOException("Cannot create ${rootfs.absolutePath}")

            onStatus("Opening Alpine rootfs archive\u2026")
            context.assets.open(ASSET_NAME).use { assetStream ->
                GzipCompressorInputStream(BufferedInputStream(assetStream)).use { gzipStream ->
                    TarArchiveInputStream(gzipStream).use { tar ->
                        var entry: TarArchiveEntry? = tar.nextTarEntry
                        var count = 0
                        while (entry != null) {
                            extractEntry(tar, entry, rootfs)
                            count++
                            if (count % 250 == 0) {
                                onStatus("Extracting Alpine rootfs\u2026 $count entries")
                            }
                            entry = tar.nextTarEntry
                        }
                        onStatus("Extracted $count entries")
                    }
                }
            }

            writeResolvConf(rootfs)
            File(rootfs, MARKER_NAME).writeText("installed\n")
            onStatus("Rootfs ready \u2014 booting Alpine\u2026")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Rootfs installation failed", e)
            rootfs.deleteRecursively()
            false
        }
    }

    private fun extractEntry(tar: TarArchiveInputStream, entry: TarArchiveEntry, rootfs: File) {
        val relPath = entry.name.removePrefix("./").trim()
        if (relPath.isEmpty()) return

        val outFile = File(rootfs, relPath)

        // Guard against path traversal ("../") entries in the archive.
        val canonicalRoot = rootfs.canonicalPath
        val canonicalOut = outFile.canonicalPath
        if (canonicalOut != canonicalRoot &&
            !canonicalOut.startsWith(canonicalRoot + File.separator)
        ) {
            Log.w(TAG, "Skipping unsafe archive entry: ${entry.name}")
            return
        }

        when {
            entry.isSymbolicLink -> {
                outFile.parentFile?.mkdirs()
                if (outFile.exists()) outFile.delete()
                Os.symlink(entry.linkName, outFile.absolutePath)
            }
            entry.isLink -> {
                // Hard link: point at an entry extracted earlier.
                outFile.parentFile?.mkdirs()
                if (outFile.exists()) outFile.delete()
                val linkTarget = File(rootfs, entry.linkName.removePrefix("./"))
                if (linkTarget.exists()) {
                    Os.link(linkTarget.absolutePath, outFile.absolutePath)
                } else {
                    Log.w(TAG, "Skipping dangling hard link: ${entry.name} -> ${entry.linkName}")
                }
            }
            entry.isDirectory -> {
                outFile.mkdirs()
            }
            entry.isFile -> {
                outFile.parentFile?.mkdirs()
                outFile.outputStream().use { out ->
                    tar.copyTo(out, BUFFER_SIZE)
                }
                // Preserve executable bits (owner, group or other).
                if (entry.mode and EXEC_BITS != 0) {
                    outFile.setExecutable(true, false)
                }
                if (entry.modificationTime != null) {
                    outFile.setLastModified(entry.modificationTime.time)
                }
            }
            else -> {
                // Device nodes, FIFOs etc. cannot be created without root.
                Log.d(TAG, "Skipping special archive entry: ${entry.name}")
            }
        }
    }

    private fun writeResolvConf(rootfs: File) {
        val etc = File(rootfs, "etc")
        if (!etc.exists()) etc.mkdirs()
        val resolv = File(etc, "resolv.conf")
        // Delete unconditionally: it may be a dangling symlink in the tarball.
        resolv.delete()
        resolv.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
    }

    /** Any of the three POSIX execute bits (0111 in octal). */
    private const val EXEC_BITS = 0b001_001_001
}
