package com.redtermapp.distro

import com.redtermapp.BuildConfig

import android.content.Context
import android.os.Build
import android.util.Log
import com.redtermapp.DnsHelper
import com.redtermapp.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class DistroInstaller(private val context: Context) {

    data class Progress(val percent: Int, val speed: String)

    data class SpaceInfo(val availableBytes: Long, val requiredBytes: Long) {
        val sufficient: Boolean get() = availableBytes >= requiredBytes
    }

    /**
     * Space needed before an install: the compressed tarball is kept alongside
     * the extracted tree, so allow roughly twice the extracted size plus a small
     * margin for the archive itself and filesystem overhead.
     */
    fun spaceFor(distro: Distro): SpaceInfo {
        val available = freeBytesAt(context.filesDir)
        val requiredMb = distro.installSizeMb.toLong() * 2L + 64L
        return SpaceInfo(available, requiredMb * 1024L * 1024L)
    }

    /**
     * Bytes this process can actually write at [path]. Uses statvfs rather than
     * File.usableSpace so the figure reflects blocks available to an unprivileged
     * user on the target filesystem.
     */
    fun freeBytesAt(path: File): Long = try {
        val st = android.system.Os.statvfs(path.absolutePath)
        st.f_bavail * st.f_frsize
    } catch (_: Exception) {
        0L
    }

    companion object {
        // POSIX stat file-type bits (st_mode & S_IFMT). android.system.Os exposes no
        // S_IF* constants, so they are written out in hex.
        private const val S_IFMT = 0xF000
        private const val S_IFLNK = 0xA000

        /**
         * The real size of [root]'s tree on storage: the sum of every regular file's
         * size, where symlinks are never followed (a link's target is counted once,
         * at its real location) and an unreadable directory is skipped rather than
         * aborting the walk. This is the figure the "Disk" screen shows, and the
         * distro card must show the same number. The card's old
         * `walkTopDown().sumOf(length())` followed the links and counted a 590 MB
         * distro as 3.26 GB.
         *
         * Iterative: a deep rootfs must not grow the stack. [java.io.File] has no
         * symlink check and [java.nio.file] needs API 26, so a link is detected with
         * lstat's S_IFLNK bit, which holds whether or not the target still exists.
         * A companion function, not an instance one: it touches no context, so it is
         * unit-testable and both screens share the very same code path.
         */
        fun treeSize(root: File): Long {
            if (isSymbolicLink(root)) return 0L
            if (!root.isDirectory) return root.length()
            var total = 0L
            val stack = ArrayDeque<File>()
            stack.addLast(root)
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (isSymbolicLink(child)) continue
                    if (child.isDirectory) stack.addLast(child) else total += child.length()
                }
            }
            return total
        }

        private fun isSymbolicLink(file: File): Boolean = try {
            val mode = android.system.Os.lstat(file.absolutePath).st_mode
            (mode and S_IFMT) == S_IFLNK
        } catch (_: Exception) {
            false
        }

        /**
         * Where this project's own images are published, and under which tag.
         *
         * Read by [ReleaseAssetDigest] to ask the release what it is actually holding
         * for an asset, at the moment a download has finished. That answer is what
         * makes an install independent of any separately published index, and so immune
         * to an image being rebuilt under the same URL.
         */
        private const val RELEASE_REPO = "GlobalTechInfo/rootfs-images"
        private const val RELEASE_TAG = "v1.0.0"

    /**
     * A failure and everything that caused it, in order, deduplicated.
     *
     * Exceptions nest, and the outer one is usually the least specific: a bare
     * "Install failed" wrapping a path, or a path wrapping an errno with no mention of
     * the operation. Walking to the root cause and printing every distinct message on
     * the way down is the difference between a report that can be acted on and one that
     * has to be guessed at.
     */
    internal fun describe(e: Throwable): String {
        val chain = mutableListOf<String>()
        var t: Throwable? = e
        var guard = 0
        while (t != null && guard++ < 12) {
            val m = t.message?.trim()
            if (!m.isNullOrEmpty() && (chain.isEmpty() || chain.last() != m)) chain += m
            t = t.cause
        }
        return chain.joinToString("\n  caused by: ")
    }


        private const val HTTP_OK = 200
        private const val HTTP_PARTIAL = 206
        private const val HTTP_RANGE_NOT_SATISFIABLE = 416
        private const val SIZE_CACHE_STALE_MS = 10L * 60L * 1000L
        private const val DIR_MODE = 493
        private const val FILE_MODE = 420

        private val sizeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "redterm-size-scan").apply { isDaemon = true }
        }

        private val ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "redterm-fs").apply { isDaemon = true }
        }

        fun formatSize(bytes: Long): String = when {
            bytes < 0L -> ""
            bytes < 1_000_000L -> "${bytes / 1000} KB"
            bytes < 1_000_000_000L -> "${"%.1f".format(bytes / 1_000_000.0)} MB"
            else -> "${"%.2f".format(bytes / 1_000_000_000.0)} GB"
        }
    }

    @Volatile
    var cancelled = false

    private var deviceAbi: String = "aarch64"

    fun setDeviceAbi(abi: String) {
        deviceAbi = abi
    }

    fun cancel() {
        cancelled = true
    }

    /**
     * Removes any half-finished install state before a fresh attempt. Only the
     * cheap marker is touched here: the rootfs is removed by [install] on its
     * own IO dispatcher, since walking a large tree must never block the UI.
     */
    fun prepareForInstall(distroName: String) {
        File(context.filesDir, "installed/$distroName").delete()
        clearSizeCache(distroName)
    }

    fun hasPartialDownload(distroName: String): Boolean =
        File(tarballDir(), "$distroName.tar.xz.part").length() > 0L

    private fun sizeCacheFile(distroName: String): File = File(context.filesDir, "sizes/$distroName")

    /**
     * Returns the last computed rootfs size, or -1 when it has never been scanned.
     * Never walks the filesystem, so it is safe to call from the main thread.
     */
    fun cachedSizeBytes(distroName: String): Long {
        val file = sizeCacheFile(distroName)
        if (!file.isFile) return -1L
        return file.readText().trim().toLongOrNull() ?: -1L
    }

    fun isSizeCacheStale(distroName: String): Boolean {
        val file = sizeCacheFile(distroName)
        if (!file.isFile) return true
        return System.currentTimeMillis() - file.lastModified() > SIZE_CACHE_STALE_MS
    }

    /**
     * Recomputes the rootfs size on a background thread. Walking tens of
     * thousands of files on the main thread causes an ANR for large distros.
     */
    fun refreshSizeCache(distroName: String, onDone: ((Long) -> Unit)? = null) {
        sizeExecutor.execute {
            val bytes = try {
                val rootfs = getRootfsDir(distroName)
                if (rootfs.isDirectory) {
                    treeSize(rootfs)
                } else {
                    -1L
                }
            } catch (_: Throwable) {
                -1L
            }
            if (bytes >= 0L) {
                try {
                    sizeCacheFile(distroName).apply {
                        parentFile?.mkdirs()
                        writeText(bytes.toString())
                    }
                } catch (_: Exception) {}
            }
            onDone?.invoke(bytes)
        }
    }

    fun clearSizeCache(distroName: String) {
        try {
            sizeCacheFile(distroName).delete()
        } catch (_: Exception) {}
    }

    suspend fun install(
        distro: Distro,
        onProgress: (Progress) -> Unit
    ) = withContext(Dispatchers.IO) {
        cancelled = false
        val rootfsDir = getRootfsDir(distro.name)
        val tarball = File(tarballDir(), "${distro.name}.tar.xz")
        val partial = File(tarballDir(), "${distro.name}.tar.xz.part")
        try {
            if (rootfsDir.exists() && !TreeRemoval.remove(rootfsDir)) {
                throw Exception(
                    "The previous ${distro.name} installation could not be removed, so a " +
                        "new one cannot be installed over it.\n\n" +
                        "It is left in place rather than half-replaced. Uninstall the " +
                        "distribution and install it again."
                )
            }
            rootfsDir.mkdirs()

            val builtInSha = distro.sha256For(deviceAbi)
            if (tarball.exists() && cachedTarballIsCurrent(distro.name, builtInSha)) {
                onProgress(Progress(100, "Cached"))
            } else {
                val tarballUrl = distro.tarballUrlFor(deviceAbi)
                Log.i("DistroInstaller", "Downloading $tarballUrl")
                var attempt = 0
                var accepted: String? = null

                while (accepted == null) {
                    downloadTarball(tarballUrl, partial, onProgress)
                    checkCancel()

                    // Refresh the index so the fast path has something current, then
                    // ask the release itself. The release is what decides: it holds the
                    // bytes, and it is asked at the moment of use, so there is no window
                    // in which a republished asset and a published index can disagree.
                    // The index and the compiled-in table are only ever hints.
                    if (attempt == 0) RootfsCatalog.refreshNow(context)
                    val expected = listOf(
                        publishedSha(distro, deviceAbi),
                        builtInSha
                    ).filter { it.isNotEmpty() }.distinct()
                    val live = ReleaseAssetDigest.of(
                        repo = RELEASE_REPO,
                        tag = RELEASE_TAG,
                        assetName = assetNameOf(tarballUrl)
                    )

                    val actual = sha256Of(partial)
                    when (DownloadIntegrity.verdict(expected, actual, live, attempt > 0)) {
                        DownloadIntegrity.Verdict.ACCEPT -> accepted = actual

                        DownloadIntegrity.Verdict.RETRY_FROM_SCRATCH -> {
                            Log.w(
                                "DistroInstaller",
                                "${distro.name} $deviceAbi: bytes match neither the release " +
                                    "nor any checksum the app holds (got ${actual.take(16)}); " +
                                    "downloading again from the start"
                            )
                            partial.delete()
                            attempt++
                        }

                        DownloadIntegrity.Verdict.REFUSE -> {
                            // Built before anything is deleted. Deleting first and
                            // hashing after is what made "got:" blank on every distro.
                            val report = DownloadIntegrity.report(
                                name = distro.name,
                                abi = deviceAbi,
                                url = tarballUrl,
                                expected = expected,
                                actual = actual,
                                liveDigest = live
                            )
                            Log.w("DistroInstaller", report)
                            partial.delete()
                            throw Exception(report)
                        }
                    }
                }

                if (tarball.exists()) tarball.delete()
                if (!partial.renameTo(tarball)) {
                    partial.copyTo(tarball, overwrite = true)
                    partial.delete()
                }
                // The sha that was verified. Recording the one this APK was built with
                // instead meant every later install compared the cached file against a
                // number that was never true of it and re-downloaded a release it had
                // already accepted.
                cachedShaFile(distro.name).writeText(accepted)
            }

            extractTarball(tarball, rootfsDir, onProgress)
            checkCancel()
            setupRootfs(rootfsDir, distro)
            saveInstalled(distro.name)
            BaseImageUpdate(context).recordInstalledAsset(
                distro.name,
                assetNameOf(distro.tarballUrlFor(deviceAbi))
            )
            Log.i("DistroInstaller", "Install complete for ${distro.name}")
        } catch (e: CancelledException) {
            Log.i("DistroInstaller", "Install cancelled for ${distro.name}")
            cleanup(distro.name, keepPartialDownload = false)
            throw e
        } catch (e: CancellationException) {
            cleanup(distro.name, keepPartialDownload = false)
            throw e
        } catch (e: Throwable) {
            Log.e("DistroInstaller", "Install failed", e)
            cleanup(distro.name, keepPartialDownload = true)
            // The whole cause chain, not just the outermost message.
            //
            // `e.message` is the last thing anyone wrote, and it is frequently the
            // least informative part. This produced:
            //
            //     Install failed: /data/.../usr/bin/bashbug: open failed:
            //     EACCES (Permission denied)
            //
            // which names a file, an errno, and nothing about which step was running
            // or what the failure was a consequence of. Every bug in this installer was
            // found by reading a full trace; a one-line summary is not a trace, and it
            // is the only thing the user ever sees.
            throw Exception("Install failed: ${describe(e)}", e)
        }
    }

    private fun tarballDir(): File =
        File(context.filesDir, "tarballs").apply { mkdirs() }

    private fun cachedShaFile(distroName: String): File =
        File(tarballDir(), "$distroName.tar.xz.sha")

    /**
     * Whether the cached tarball is the one the index currently describes.
     *
     * The asset URL never changes when a release asset is replaced, so "the file is
     * here and its checksum matches" is not enough on its own -- it matches whatever
     * sha the index held when it was downloaded, and a rebuilt asset at the same URL
     * looks identical to the cache. Recording the sha it arrived with is what lets a
     * later install notice the release moved on.
     *
     * A tarball cached before this was recorded, and any tarball with no sha on the
     * index to compare against, is discarded once: neither can be shown to be current.
     */
    private fun cachedTarballIsCurrent(distroName: String, expectedSha: String): Boolean {
        val tarball = File(tarballDir(), "$distroName.tar.xz")
        if (!tarball.exists()) return false
        if (expectedSha.isEmpty()) return false
        val recorded = cachedShaFile(distroName).takeIf { it.exists() }?.readText() ?: ""
        if (recorded != expectedSha) {
            Log.i(
                "DistroInstaller",
                "Cached tarball for $distroName was fetched at a different sha " +
                    "(${recorded.take(12)}), discarding it"
            )
            tarball.delete()
            cachedShaFile(distroName).delete()
            return false
        }
        return true
    }

    fun hasCachedTarball(distroName: String): Boolean =
        File(tarballDir(), "$distroName.tar.xz").exists() &&
            cachedShaFile(distroName).exists()

    /**
     * Restores a distro to its freshly extracted state: wipes installed
     * packages, caches and shell configs. Uses the cached base tarball when
     * available, otherwise falls back to a fresh download.
     */
    suspend fun resetToDefault(
        distroName: String,
        onProgress: (Progress) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        cancelled = false
        val distro = com.redtermapp.distro.DistroRegistry.allDistros
            .firstOrNull { it.name == distroName }
        if (distro == null) return@withContext false
        try {
            val rootfsDir = getRootfsDir(distroName)
            if (rootfsDir.exists()) {
                rootfsDir.deleteRecursively()
            }
            rootfsDir.mkdirs()

            val tarball = File(tarballDir(), "$distroName.tar.xz")
            val expectedSha = distro.sha256For(deviceAbi)
            val tarballUsable = tarball.exists() &&
                (expectedSha.isEmpty() || checksumMatches(tarball, expectedSha))
            if (!tarballUsable) {
                install(distro, onProgress)
                return@withContext true
            }
            extractTarball(tarball, rootfsDir, onProgress)
            checkCancel()
            setupRootfs(rootfsDir, distro)
            saveInstalled(distroName)
            Log.i("DistroInstaller", "Reset complete for $distroName")
            true
        } catch (e: CancelledException) {
            cleanup(distroName, keepPartialDownload = false)
            false
        } catch (e: Throwable) {
            Log.e("DistroInstaller", "Reset failed", e)
            cleanup(distroName, keepPartialDownload = true)
            throw Exception("Reset failed: ${e.message}", e)
        }
    }

    class CancelledException : Exception("Installation cancelled")

    private fun checkCancel() {
        if (cancelled) throw CancelledException()
    }

    private fun cleanup(distroName: String, keepPartialDownload: Boolean) {
        try {
            getRootfsDir(distroName).deleteRecursively()
        } catch (_: Exception) {}
        if (!keepPartialDownload) {
            try {
                File(tarballDir(), "$distroName.tar.xz.part").delete()
            } catch (_: Exception) {}
        }
        try {
            File(context.cacheDir, "${distroName}.tar.xz").delete()
        } catch (_: Exception) {}
        try {
            File(context.filesDir, "installed/$distroName").delete()
        } catch (_: Exception) {}
        clearSizeCache(distroName)
    }

    private fun progressFor(downloaded: Long, total: Long): Int =
        if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 99) else 0

    private suspend fun downloadTarball(
        urlString: String,
        partial: File,
        onProgress: (Progress) -> Unit,
        allowRestart: Boolean = true
    ) {
        partial.parentFile?.mkdirs()
        var resumeFrom = if (partial.exists()) partial.length() else 0L
        if (resumeFrom <= 0L) {
            partial.delete()
            resumeFrom = 0L
        }
        checkCancel()

        val conn = URL(urlString).openConnection() as HttpURLConnection
        conn.connectTimeout = 30000
        conn.readTimeout = 120000
        conn.instanceFollowRedirects = true
        if (resumeFrom > 0L) {
            conn.setRequestProperty("Range", "bytes=$resumeFrom-")
        }
        conn.connect()

        val responseCode = conn.responseCode
        if (responseCode == HTTP_RANGE_NOT_SATISFIABLE && allowRestart && resumeFrom > 0L) {
            conn.disconnect()
            partial.delete()
            downloadTarball(urlString, partial, onProgress, allowRestart = false)
            return
        }

        val resumed = responseCode == HTTP_PARTIAL && resumeFrom > 0L
        if (responseCode != HTTP_OK && !resumed) {
            conn.disconnect()
            throw Exception("HTTP $responseCode for $urlString")
        }

        val alreadyDownloaded = if (resumed) resumeFrom else 0L
        val contentLength = conn.contentLengthLong
        val total = if (contentLength > 0L) alreadyDownloaded + contentLength else 0L
        if (resumed) {
            onProgress(Progress(progressFor(alreadyDownloaded, total), "Resuming"))
        }

        try {
            val buffer = ByteArray(16384)
            var received = 0L
            FileOutputStream(partial, resumed).use { output ->
                conn.inputStream.use { input ->
                    var runBytes = 0L
                    val startTime = System.currentTimeMillis()
                    while (true) {
                        checkCancel()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        runBytes += read
                        val elapsed = ((System.currentTimeMillis() - startTime) / 1000L).coerceAtLeast(1L)
                        onProgress(
                            Progress(
                                progressFor(alreadyDownloaded + runBytes, total),
                                "${runBytes / 1024 / elapsed} KB/s"
                            )
                        )
                    }
                    output.flush()
                    received = runBytes
                }
            }
            // A short read is a failed download, and it used to be reported as a
            // checksum mismatch: the partial file is present and simply does not match,
            // so the error named corruption instead of the connection dropping. The
            // length is known, so check it here where it can still be named as itself.
            val finalLength = alreadyDownloaded + received
            if (total > 0L && finalLength < total) {
                throw Exception(
                    "Download incomplete: got $finalLength of $total bytes from $urlString"
                )
            }
            if (received == 0L && alreadyDownloaded == 0L) {
                throw Exception("The server returned no data for $urlString")
            }
        } catch (e: Exception) {
            if (!cancelled && partial.length() == 0L) partial.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * The checksum the release index currently publishes for this asset.
     *
     * [DistroRegistry.allDistros] is the published catalogue when one has been fetched
     * and the built-in one otherwise, so this is the release's own manifest first and
     * the APK's compiled-in fallback second. That order is the whole point: an APK
     * cannot know about an image rebuilt after it was built, and the release can.
     */
    private fun publishedSha(distro: Distro, deviceAbi: String): String =
        DistroRegistry.allDistros.firstOrNull { it.name == distro.name }
            ?.sha256For(deviceAbi).orEmpty()

    private fun checksumMatches(file: File, expectedSha256: String): Boolean =
        file.exists() && sha256Of(file).equals(expectedSha256, ignoreCase = true)

    private fun sha256Of(file: File): String {
        if (!file.exists()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun getNativeXz(): File? {
        val abis = android.os.Build.SUPPORTED_64_BIT_ABIS
        if (abis.isEmpty() || abis[0] != "arm64-v8a") return null
        val xzDir = File(context.codeCacheDir, "xz")
        val xzBin = File(xzDir, "xz")
        val xzLib = File(xzDir, "liblzma.so.5")
        val stamp = File(xzDir, "asset-sha")
        // A release upgrade swaps the packaged pair out from under the cache:
        // the stamp records which asset bytes it was extracted from, so a
        // refreshed asset re-extracts instead of running the stale binary.
        val assetSha = assetSha256("xz/bin/xz") + assetSha256("xz/lib/liblzma.so.5")
        if (xzBin.canExecute() && xzLib.canRead() && stamp.exists() && stamp.readText() == assetSha) {
            return xzBin
        }
        try {
            xzDir.mkdirs()
            context.assets.open("xz/lib/liblzma.so.5").use { input ->
                FileOutputStream(xzLib).use { input.copyTo(it) }
            }
            xzLib.setReadable(true, true)
            context.assets.open("xz/bin/xz").use { input ->
                FileOutputStream(xzBin).use { input.copyTo(it) }
            }
            xzBin.setReadable(true, true)
            xzBin.setExecutable(true, true)
            stamp.writeText(assetSha)
            if (xzBin.canExecute()) return xzBin
        } catch (e: Exception) {
            Log.w("DistroInstaller", "Native xz not available", e)
            xzBin.delete()
            xzLib.delete()
            stamp.delete()
        }
        return null
    }

    private fun assetSha256(assetPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.assets.open(assetPath).use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Extracts a base image for the updater, keeping permission repair in the
     * same place as a normal install so an updated rootfs is usable.
     */
    suspend fun extractBaseImage(
        tarball: File,
        dest: File,
        onProgress: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        extractTarball(tarball, dest, { progress -> onProgress("${progress.percent}%") })
    }

    /**
     * Extract a tarball whose compression is not known in advance, by its magic
     * bytes. The shipped images are all xz, but a local file the user brings in
     * may be gzip or uncompressed tar, and opening it as xz reads every entry as
     * garbage. [TarballFormat.detect] picks the wrapper; xz keeps its native
     * fast path and the rest stream through the JVM.
     */
    private suspend fun extractTarballAuto(
        tarball: File,
        dest: File,
        onProgress: (Progress) -> Unit
    ) = withContext(Dispatchers.IO) {
        // These sources (a registry layer, a URL tarball, a picked file) are standard
        // rootfs archives: many top-level directories (bin/, etc/, usr/), never wrapped
        // in a single directory. The blind prefix-strip off the first entry hoisted the
        // whole bin/ tree to root and dropped /bin/sh, so stripping is disabled here.
        // The catalogue path (extractTarball called without this flag) is unchanged.
        val compression = TarballFormat.detect(TarballFormat.readMagic(tarball))
        when (compression) {
            TarballFormat.Compression.XZ -> extractTarball(tarball, dest, onProgress, stripPrefix = false)
            TarballFormat.Compression.GZIP -> {
                val total = tarball.length()
                FileInputStream(tarball).use { fis ->
                    java.util.zip.GZIPInputStream(fis).use { gz ->
                        BufferedInputStream(gz, 65536).use { bis ->
                            TarArchiveInputStream(bis).use { tarIn ->
                                extractTarEntries(tarIn, dest, total, onProgress, stripPrefix = false)
                            }
                        }
                    }
                }
            }
            TarballFormat.Compression.PLAIN -> {
                val total = tarball.length()
                FileInputStream(tarball).use { fis ->
                    BufferedInputStream(fis, 65536).use { bis ->
                        TarArchiveInputStream(bis).use { tarIn ->
                            extractTarEntries(tarIn, dest, total, onProgress, stripPrefix = false)
                        }
                    }
                }
            }
            TarballFormat.Compression.UNKNOWN ->
                throw Exception("This file is not a tarball (not xz, gzip or plain tar).")
        }
    }

    /** Where a local-install tarball comes from. */
    sealed class InstallSource {
        /** A file the user picked. */
        data class Local(val uri: android.net.Uri) : InstallSource()
        /** A tarball hosted somewhere. */
        data class Url(val url: String) : InstallSource()
        /** A Docker/OCI image reference, e.g. `ubuntu:22.04`. */
        data class Registry(val reference: String) : InstallSource()
    }

    /**
     * Install a distro from any source the user provides — a picked file, a URL,
     * or a registry image — instead of the registry's own downloads. The source
     * decides how the bytes arrive; everything after that is shared: stage to a
     * file, unpack, record the install. A source that yields bytes that are not
     * a tarball fails the unpack, not a checksum.
     */
    suspend fun installFromSource(
        name: String,
        source: InstallSource,
        onProgress: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        when (source) {
            is InstallSource.Local -> installFromLocalFile(name, source.uri, onProgress)
            is InstallSource.Url -> installFromUrl(name, source.url, onProgress)
            is InstallSource.Registry -> installFromRegistry(name, source.reference, onProgress)
        }
    }

    private suspend fun installFromUrl(
        name: String, url: String, onProgress: (String) -> Unit
    ) {
        val key = validateKey(name)
        prepareFreshRootfs(key, onProgress)
        val staged = File(tarballDir(), "local-$key.tarball")
        val partial = File(tarballDir(), "local-$key.tarball.part")
        onProgress("Downloading $url …")
        downloadTarball(url, partial, { p -> onProgress("${p.percent}%") })
        if (!partial.renameTo(staged)) {
            partial.copyTo(staged, overwrite = true)
        }
        partial.delete()
        onProgress("Extracting…")
        extractTarballAuto(staged, getRootfsDir(key)) { p -> onProgress("${p.percent}%") }
        saveInstalled(key)
        onProgress("Done")
    }

    private suspend fun installFromRegistry(
        name: String, reference: String, onProgress: (String) -> Unit
    ) {
        val key = validateKey(name)
        prepareFreshRootfs(key, onProgress)
        val rootfs = getRootfsDir(key)
        val layerDir = File(tarballDir(), "registry-$key")
        val layers = RegistryPuller.pull(reference, deviceAbi, layerDir, onProgress).layers
        // Unpack in order: a later layer overwrites an earlier file, the way the
        // registry built the image.
        layers.forEachIndexed { i, layer ->
            onProgress("Unpacking layer ${i + 1} of ${layers.size}…")
            extractTarballAuto(layer, rootfs) { }
            layer.delete()
        }
        layerDir.deleteRecursively()
        saveInstalled(key)
        onProgress("Done")
    }

    private fun validateKey(name: String): String {
        val key = name.trim().lowercase()
        require(key.isNotEmpty() && key.matches(Regex("[a-z0-9][a-z0-9._-]{0,31}"))) {
            "The distro name must be short letters, numbers, dots, dashes or underscores"
        }
        return key
    }

    private fun prepareFreshRootfs(key: String, onProgress: (String) -> Unit) {
        val rootfsDir = getRootfsDir(key)
        if (rootfsDir.exists() && !TreeRemoval.remove(rootfsDir)) {
            throw Exception(
                "The previous $key installation could not be removed, so a new one " +
                    "cannot be installed over it. Uninstall it first."
            )
        }
        rootfsDir.mkdirs()
        onProgress("Preparing…")
    }

    /**
     * Install a distro from a tarball the user picked, not from the registry:
     * copy it out of the content resolver, extract it under [name], and record
     * the install. No download, no sha check against a URL — the file *is* the
     * image, and a wrong one fails the extraction rather than a checksum.
     *
     * [name] is the distro key the session picker and rootfs dir are built from,
     * so it is validated to safe characters: a key with a slash would escape
     * the rootfs directory.
     */
    suspend fun installFromLocalFile(
        name: String,
        uri: android.net.Uri,
        onProgress: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val key = validateKey(name)
        prepareFreshRootfs(key, onProgress)
        onProgress("Copying the file…")
        val staged = File(tarballDir(), "local-$key.tarball")
        context.contentResolver.openInputStream(uri).use { input ->
            if (input == null) throw Exception("Could not read the chosen file.")
            input.copyTo(staged.outputStream())
        }
        if (staged.length() == 0L) throw Exception("The chosen file is empty.")
        onProgress("Extracting…")
        extractTarballAuto(staged, getRootfsDir(key)) { p -> onProgress("${p.percent}%") }
        saveInstalled(key)
        onProgress("Done")
    }

    private suspend fun extractTarball(
        tarball: File,
        dest: File,
        onProgress: (Progress) -> Unit,
        stripPrefix: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val nativeXz = getNativeXz()
        if (nativeXz != null) {
            try {
                extractWithNativeXz(nativeXz, tarball, dest, onProgress, stripPrefix)
            } catch (e: CancelledException) {
                throw e
            } catch (e: Exception) {
                Log.w("DistroInstaller", "Native xz failed, falling back to Java", e)
                extractWithJavaXz(tarball, dest, onProgress, stripPrefix)
            }
        } else {
            extractWithJavaXz(tarball, dest, onProgress, stripPrefix)
        }
    }

    private fun extractWithNativeXz(
        xzBin: File, tarball: File, dest: File,
        onProgress: (Progress) -> Unit, stripPrefix: Boolean = true
    ) {
        val pb = ProcessBuilder(xzBin.absolutePath, "-dc", tarball.absolutePath)
        pb.environment()["LD_LIBRARY_PATH"] = xzBin.parentFile!!.absolutePath
        val process = pb.start()
        try {
            process.inputStream.use { input ->
                BufferedInputStream(input, 65536).use { bis ->
                    TarArchiveInputStream(bis).use { tarIn ->
                        extractTarEntries(tarIn, dest, tarball.length(), onProgress, stripPrefix)
                    }
                }
            }
            val exitCode = process.waitFor()
            if (exitCode != 0) {
                throw Exception("Native xz decompressor failed (exit $exitCode), falling back")
            }
        } catch (e: CancelledException) {
            killProcess(process)
            throw e
        } catch (e: Exception) {
            killProcess(process)
            throw e
        }
    }

    private fun killProcess(process: Process) {
        process.destroy()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.destroyForcibly()
        }
    }

    private fun extractWithJavaXz(
        tarball: File, dest: File,
        onProgress: (Progress) -> Unit, stripPrefix: Boolean = true
    ) {
        try {
            val total = tarball.length()
            var extracted = 0L
            FileInputStream(tarball).use { fis ->
                XZCompressorInputStream(fis).use { xzIn ->
                    BufferedInputStream(xzIn, 65536).use { bis ->
                        TarArchiveInputStream(bis).use { tarIn ->
                            extractTarEntries(tarIn, dest, total, onProgress, stripPrefix)
                        }
                    }
                }
            }
        } catch (e: NoClassDefFoundError) {
            throw Exception("Missing compression library: ${e.message}")
        }
    }

    private fun extractTarEntries(
        tarIn: TarArchiveInputStream, dest: File,
        totalCompressed: Long, onProgress: (Progress) -> Unit,
        stripPrefix: Boolean = true
    ) = RootfsInstallExtractor.extract(
        tarIn, dest, totalCompressed, ::checkCancel,
        { pct -> onProgress(Progress(pct, "Extracting")) },
        { message -> Log.i("DistroInstaller", message) },
        stripPrefix = stripPrefix
    ).also {
        // Reported, because an unapplied mode is silent until a package manager
        // mentions it several sessions later and names only the directory.
        //
        //   warning: directory permissions differ on /tmp/
        //   filesystem: 775  package: 1777
        //
        // says nothing about the chmod that never happened. The count and the first
        // few are enough to act on; all of them could be tens of thousands.
        val failures = RootfsInstallExtractor.modeFailures
        if (failures.isNotEmpty()) {
            AppLog.w(
                context, "installer",
                "${failures.size} file mode(s) could not be applied during extraction" +
                    (if (failures.size > failures.take(5).size) {
                        "; first 5: ${failures.take(5).joinToString("; ")}"
                    } else {
                        ": ${failures.joinToString("; ")}"
                    })
            )
        }
    }

    /**
     * Refreshes the rootfs resolver configuration from the device.
     *
     * Android hands out DNS servers over DHCP, so they change whenever the
     * phone joins a different network or switches between Wi-Fi and mobile
     * data. A resolv.conf written only at install time therefore goes stale and
     * every package manager fails with name-resolution errors ("temporary
     * error" from apk, "Unable to locate package" from apt) while the device is
     * plainly online. Running this before each launch keeps the distro in step
     * with the network it is actually on.
     */
    fun refreshNetworkConfig(distroName: String) {
        val rootfs = getRootfsDir(distroName)
        if (!rootfs.isDirectory) return
        try {
            writeResolvConf(rootfs)
        } catch (_: Exception) {
        }
    }

    private fun getAndroidDnsServers(): List<String> =
        DnsHelper.getAndroidDnsServers(context)

    private fun writeResolvConf(rootfs: File) {
        val resolv = File(rootfs, "etc/resolv.conf")
        resolv.parentFile?.mkdirs()
        val lines = mutableListOf<String>()
        val dns = getAndroidDnsServers()
        for (s in dns) {
            lines.add("nameserver $s")
        }
        if (dns.size < 3) {
            for (fallback in listOf("8.8.8.8", "1.1.1.1")) {
                if (!lines.any { it.contains(fallback) }) {
                    lines.add("nameserver $fallback")
                }
            }
        }
        safeWriteText(resolv, lines.joinToString("\n") + "\n")
    }

    private fun ensureSupplementaryGroups(rootfs: File) {
        val group = File(rootfs, "etc/group")
        group.parentFile?.mkdirs()
        val existing = if (group.exists()) group.readText() else ""
        val sb = StringBuilder(existing)
        val baseEntries = listOf(
            "root:x:0:root", "wheel:x:0:root",
            "inet:x:3003:", "everybody:x:9997:"
        )
        for (entry in baseEntries) {
            val name = entry.substringBefore(':')
            if (!existing.contains(":$name")) {
                if (sb.isNotEmpty() && !sb.endsWith('\n')) sb.append('\n')
                sb.append(entry).append('\n')
            }
        }
        try {
            val status = java.io.File("/proc/self/status").readLines()
            val groupsLine = status.firstOrNull { it.startsWith("Groups:") } ?: return
            val gids = groupsLine.removePrefix("Groups:").trim().split("\\s+".toRegex())
            for (gidStr in gids) {
                val gid = gidStr.toIntOrNull() ?: continue
                if (gid <= 0) continue
                val name = "android_$gid"
                if (!existing.contains(":$name:")) {
                    if (!sb.endsWith('\n')) sb.append('\n')
                    sb.append("$name:x:$gid:\n")
                }
            }
        } catch (_: Exception) {}
        safeWriteText(group, sb.toString())
    }

    private fun ensureWritable(file: File) {
        if (file.exists()) ensureOwnerAccess(file)
        file.parentFile?.let { if (!it.canWrite()) ensureOwnerAccess(it) }
    }

    private fun safeWriteText(file: File, text: String) {
        ensureWritable(file)
        file.writeText(text)
    }

    private fun safeAppendText(file: File, text: String) {
        ensureWritable(file)
        file.appendText(text)
    }

    private fun setupRootfs(rootfs: File, distro: Distro) {
        val uid = android.os.Process.myUid()
        val passwd = File(rootfs, "etc/passwd")
        if (!passwd.exists() || !passwd.readText().contains(":$uid:")) {
            passwd.parentFile?.mkdirs()
            safeAppendText(passwd, "root:x:$uid:0:root:/root:/bin/sh\n")
        }
        ensureSupplementaryGroups(rootfs)
        val hosts = File(rootfs, "etc/hosts")
        if (!hosts.exists() || !hosts.readText().contains("127.0.0.1")) {
            hosts.parentFile?.mkdirs()
            safeWriteText(hosts, "127.0.0.1 localhost\n::1 localhost\n")
        }
        writeResolvConf(rootfs)
        val fstab = File(rootfs, "etc/fstab")
        if (!fstab.exists()) {
            safeWriteText(fstab, "none /proc proc defaults 0 0\nnone /sys sysfs defaults 0 0\n")
        }
        createDeviceNodes(rootfs)
        repairRootfs(rootfs)
    }

    // There is deliberately no post-extract permission repair here any more.
    //
    // There used to be one, and it existed for a real reason: this file's extractor
    // chmod'd every directory to 0755 as it created it, which flattened /tmp to 0755
    // and /root to 0755, and every later pacman transaction reported the difference:
    //
    //   warning: directory permissions differ on /tmp/
    //   filesystem: 755  package: 1777
    //   warning: directory permissions differ on /root/
    //   filesystem: 755  package: 750
    //
    // The repair walked the whole tree and chmod'd again, which could only ever agree
    // with the flattening the extractor had already done. Fixing the extractor was the
    // only thing that could produce the right answer; see extractTarEntries.
    //
    // It also means the mode recorded by the package is the mode on disk, so pacman has
    // nothing to warn about, and /tmp is world-writable again.

    private fun ensureOwnerAccess(file: File) {
        chmod(file, if (file.isDirectory) DIR_MODE else FILE_MODE)
    }

    private fun chmod(file: File, mode: Int) {
        try {
            android.system.Os.chmod(file.absolutePath, mode)
        } catch (e: Exception) {
            file.setReadable(true, true)
            file.setWritable(true, true)
            file.setExecutable(file.isDirectory || !file.name.endsWith(".so"), true)
        }
    }

    fun repairRootfs(rootfs: File): String {
        val repairs = mutableListOf<String>()
        val uid = android.os.Process.myUid()

        val passwd = File(rootfs, "etc/passwd")
        if (!passwd.exists() || !passwd.readText().contains(":$uid:")) {
            passwd.parentFile?.mkdirs()
            safeAppendText(passwd, "root:x:$uid:0:root:/root:/bin/sh\n")
            repairs.add("Added passwd entry for uid $uid")
        }
        ensureSupplementaryGroups(rootfs)
        val hosts = File(rootfs, "etc/hosts")
        if (!hosts.exists() || !hosts.readText().contains("127.0.0.1")) {
            hosts.parentFile?.mkdirs()
            safeWriteText(hosts, "127.0.0.1 localhost\n::1 localhost\n")
            repairs.add("Created /etc/hosts")
        }

        File(rootfs, "root").mkdirs()
        repairs.add("Created /root")

        val subdirs = rootfs.listFiles()?.filter { it.isDirectory && it.name.contains('-') } ?: emptyList()
        for (subdir in subdirs) {
            val innerBin = File(subdir, "bin")
            if (innerBin.exists()) {
                repairs.add("Found nested rootfs in ${subdir.name}/, migrating...")
                subdir.listFiles()?.forEach { file ->
                    val dest = File(rootfs, file.name)
                    if (file.isDirectory) {
                        file.copyRecursively(dest, overwrite = true)
                        file.deleteRecursively()
                    } else {
                        file.copyTo(dest, overwrite = true)
                        file.delete()
                    }
                }
                repairs.add("Migrated files from ${subdir.name}/ to rootfs")
            }
        }

        val busybox = File(rootfs, "bin/busybox")
        if (busybox.exists()) {
            if (!busybox.canExecute()) {
                busybox.setExecutable(true, true)
                repairs.add("Made bin/busybox executable")
            }
            val sh = File(rootfs, "bin/sh")
            if (!sh.exists() || !sh.canExecute()) {
                sh.delete()
                try {
                    android.system.Os.symlink("busybox", sh.absolutePath)
                } catch (_: Exception) {
                    busybox.copyTo(sh, overwrite = true)
                    sh.setExecutable(true, true)
                    repairs.add("Copied bin/busybox -> bin/sh")
                }
                if (sh.canExecute()) {
                    repairs.add("bin/sh is now executable")
                } else {
                    repairs.add("WARN: bin/sh still not executable")
                }
            }
        } else {
            repairs.add("WARN: bin/busybox not found in rootfs")
            val binDir = File(rootfs, "bin")
            if (binDir.exists()) {
                val contents = binDir.list()?.joinToString(", ") ?: "empty"
                repairs.add("bin/ contents: $contents")
            } else {
                repairs.add("bin/ directory missing!")
            }
        }

        val resolv = File(rootfs, "etc/resolv.conf")
        if (!resolv.exists()) {
            writeResolvConf(rootfs)
            repairs.add("Created etc/resolv.conf with Android DNS")
        } else {
            val dns = getAndroidDnsServers()
            val content = resolv.readText()
            val needsDns = dns.any { !content.contains(it) }
            if (needsDns) {
                writeResolvConf(rootfs)
                repairs.add("Updated etc/resolv.conf with Android DNS")
            }
        }

        return repairs.joinToString("\n")
    }

    fun isInstalled(distroName: String): Boolean =
        File(context.filesDir, "installed/${distroName}").exists()

    fun getRootfsDir(distroName: String): File =
        File(context.filesDir, "rootfs/$distroName")

    private fun assetNameOf(url: String): String = url.substringAfterLast('/')

    fun saveInstalled(distroName: String) {
        File(context.filesDir, "installed").mkdirs()
        File(context.filesDir, "installed/$distroName").writeText(distroName)
        // The tree is final now, so refresh the size cache. Home, settings and the
        // widget read it; without this they keep showing the pre-install figure until
        // the ten-minute stale gate, which reads like the distro's size is frozen.
        refreshSizeCache(distroName)
    }

    fun getInstalledDistros(): List<String> {
        val dir = File(context.filesDir, "installed")
        return if (dir.exists()) dir.list()?.toList() ?: emptyList() else emptyList()
    }

    /**
     * Creates `<outDir>/<name>_backup.tar.gz` from the extracted rootfs.
     * Blocking: call from a background thread.
     *
     * Writes to a `.part` file and only renames on success, so an interrupted
     * run can never leave a truncated archive that later fails validation. The
     * child process output is always drained before waiting, otherwise a full
     * pipe buffer deadlocks tar mid-archive.
     */
    /** Outcome of a backup attempt, carrying a human-readable reason on failure. */
    /**
     * @param note something the user should know about a *successful* backup: entries
     *   that could not be included. Never a reason to throw the archive away — refusing
     *   over a handful of entries costs the user a multi-gigabyte reinstall, which is
     *   far worse than a backup with something small missing — but never silent either,
     *   because a backup that quietly lacks files is how a restore turns into a repair job.
     */
    data class BackupResult(val file: File?, val reason: String?, val note: String? = null) {
        val succeeded: Boolean get() = file != null
    }

    fun backup(distroName: String, outDir: File): File? =
        backupDetailed(distroName, outDir, replace = true).file


    /**
     * Backs up a rootfs without ever leaving the user without a usable archive.
     *
     * The archive is built as `<name>.part` first, so a crash, a full disk or a
     * tar error can never corrupt or destroy the previous good backup. The new
     * archive is only swapped in once it is complete, and the swap itself keeps
     * the old archive recoverable until the rename has succeeded.
     */
    /**
     * Rough size of the archive a rootfs will produce.
     *
     * Takes the real size from the archive plan, which has already walked the tree, and
     * assumes only 40% compression. Cheap compared to running tar, and it turns a doomed
     * multi-gigabyte write into an immediate, explainable refusal.
     */
    private fun estimateBackupBytes(plannedBytes: Long, previous: File?): Long {
        val previousSize = previous?.takeIf { it.exists() }?.length() ?: 0L
        val largest = maxOf(plannedBytes, previousSize)
        return (largest / 5).coerceAtLeast(64L * 1024 * 1024)
    }

    /**
     * The absolute paths inside a rootfs that proot recreates at launch.
     *
     * They exist on device storage as unreadable stubs, tar cannot read them, and they
     * must never be in a backup. Derived from the launcher's own bind list so a bind
     * added there cannot be forgotten here. `/data` and `/media` are deliberately absent:
     * the launcher does not bind them, so they may hold real content.
     */
    private fun prootBoundPaths(rootfsDir: File): Set<String> =
        (ProotLaunch.BOUND_DIRS + ProotLaunch.BOUND_FILES)
            .map { rootfsDir.absolutePath.trimEnd('/') + it }
            .toSet()

    /**
     * Counts the members of an archive by listing it, or -1 if it will not read.
     *
     * `tar -tzf` walks headers only, so this costs metadata reads rather than a second
     * full pass, and it is the same tool that wrote the archive — no second opinion about
     * what a valid tar is.
     */
    private fun countArchiveMembers(archive: File): Int = TarMembers.count(archive)

    /**
     * @param onPhase a short line of progress: a name and a fraction, so a caller can show
     *   a bar. Backups take minutes for a real distro and a dialog that says only
     *   "backing up" is indistinguishable from one that has hung.
     */
    fun backupDetailed(
        distroName: String,
        outDir: File,
        replace: Boolean,
        onPhase: ((String, Float) -> Unit)? = null
    ): BackupResult {
        if (!outDir.exists() && !outDir.mkdirs()) {
            return BackupResult(null, "Cannot create $outDir")
        }
        val rootfsDir = getRootfsDir(distroName)
        val parent = rootfsDir.parentFile
            ?: return BackupResult(null, "Cannot locate the rootfs parent directory")
        if (!rootfsDir.isDirectory) {
            return BackupResult(null, "$distroName is not installed")
        }

        val target = File(outDir, "${distroName}_backup.tar.gz")
        val partial = File(outDir, "${distroName}_backup.tar.gz.part")
        val previous = File(outDir, "${distroName}_backup.tar.gz.old")

        if (target.exists() && !replace) {
            return BackupResult(null, "A backup already exists")
        }

        // A stale .part from a killed process would otherwise be silently reused.
        partial.delete()
        previous.delete()

        // Estimate from the real rootfs size. The old estimate was a flat 64 MB, or
        // the previous archive's length, so a multi-gigabyte distro always passed the
        // check and then tar ran out of space part way through, which is why backup
        // worked for Alpine and failed for Debian and Kali. Rootfs contents compress
        // to well under half, but the estimate stays deliberately pessimistic
        // because being wrong here only means a clear refusal instead of a
        // half-written archive.
        // Plan the contents first. This is also the walk that sizes the rootfs, so the
        // tree is read once rather than twice, and it is what keeps the archiver from
        // ever meeting a file type it cannot represent: toybox has no case for a unix
        // socket and fails the entire archive on one, which is what broke Arch backups.
        val bound = prootBoundPaths(rootfsDir)
        // Before planning, not after: a file that cannot be read is one that would be
        // left out of the archive, and a backup missing /etc/shadow still reports success
        // and restores into a distro where login cannot work.
        val repaired = RootfsArchive.makeReadable(rootfsDir, bound)
        if (repaired.files > 0 || repaired.directories > 0) {
            AppLog.i(
                context, "installer",
                "backup $distroName made readable for archiving: " +
                    "${repaired.files} files, ${repaired.directories} directories"
            )
        }
        onPhase?.invoke("Reading files", 0f)
        val plan = RootfsArchive.plan(rootfsDir, bound)
        if (plan.entries.isEmpty()) {
            return BackupResult(null, "Nothing to back up in $distroName")
        }
        // Reported, never fatal. The first version of this refused outright and threw
        // away the install over five entries, which is a far worse outcome than a backup
        // that is missing five dangling symlinks — and the note travels with the result,
        // so the user is told rather than left to find out during a restore.
        val unreadable = plan.skipped.filter { it.reason == "not readable" }
        val skipNote = RootfsArchive.describeSkipped(plan.skipped)
        val note = when {
            unreadable.isEmpty() -> null
            else -> "${unreadable.size} could not be read and are not in the archive " +
                "(${unreadable.take(3).joinToString { it.path }})"
        }
        if (note != null) {
            AppLog.w(context, "installer", "backup $distroName incomplete: $note")
        }
        val skippedNote = skipNote
        if (skippedNote != null) {
            AppLog.i(context, "installer", "backup $distroName excludes: $skippedNote")
        }

        val free = freeBytesAt(outDir)
        val estimate = estimateBackupBytes(plan.contentBytes, target)
        if (free in 1 until estimate) {
            val message = "Not enough storage space: need about ${formatSize(estimate)}, " +
                "only ${formatSize(free)} free"
            AppLog.w(context, "installer", "backup $distroName: $message")
            return BackupResult(null, message)
        }

        return try {
            // The list is written out rather than passed as `--exclude` patterns: how a
            // given tar matches an exclude pattern is its own business, and getting it
            // wrong fails silently — the entry is archived anyway, or a real path is
            // dropped. A list of exactly what to archive cannot be misread, and
            // `--no-recursion` stops tar from descending into anything not on it.
            val listFile = File(outDir, "${distroName}_backup.list")
            listFile.bufferedWriter().use { writer ->
                for (entry in plan.entries) {
                    writer.write(entry)
                    writer.newLine()
                }
            }
            onPhase?.invoke("Writing archive", 0.45f)
            val proc = ProcessBuilder(
                "tar", "--no-recursion", "-czf", partial.absolutePath,
                "-C", parent.absolutePath, "-T", listFile.absolutePath
            ).redirectErrorStream(true).start()
            // Drain before waitFor so tar can never block on a full pipe.
            val output = proc.inputStream.readBytes().toString(Charsets.UTF_8).trim()
            val code = proc.waitFor()
            listFile.delete()

            // A non-empty archive is not a usable one. A disk that filled part way
            // through, or a process killed, can leave something that opens and even
            // lists but has no rootfs in it, and that is exactly what a backup is for
            // not to be. Reading the archive back through the same tar is cheap — it
            // walks metadata, not contents — and turns a silent bad backup into a
            // refusal.
            onPhase?.invoke("Verifying archive", 0.75f)
            val listed = if (code == 0) countArchiveMembers(partial) else -1
            if (code != 0 || partial.length() <= 0L || listed != plan.entries.size) {
                val remaining = freeBytesAt(outDir)
                val reason = when {
                    code != 0 && remaining < 64L * 1024 * 1024 ->
                        "Ran out of storage space (${formatSize(remaining)} left)"
                    code != 0 ->
                        "tar error: ${output.takeLast(180)}"
                    listed < 0 ->
                        "The archive could not be read back after it was written"
                    else ->
                        "The archive holds $listed of ${plan.entries.size} files"
                }
                Log.w("DistroInstaller", "Backup of $distroName failed (code $code): $output")
                partial.delete()
                // Mirrored into the app log: android.util.Log is invisible in
                // Diagnostics, so a backup that failed for any reason used to leave
                // no trace the user could read or share.
                AppLog.w(
                    context, "installer",
                    "backup $distroName FAILED reason=$reason" +
                        (skippedNote?.let { "; excluded $it" } ?: "")
                )
                BackupResult(null, reason)
            } else {
                // Swap atomically-ish: park the old archive, install the new one,
                // then drop the old only once the new archive is in place.
                val hadPrevious = target.exists()
                if (hadPrevious && !target.renameTo(previous)) {
                    BackupResult(null, "Cannot replace the existing backup")
                } else if (partial.renameTo(target)) {
                    previous.delete()
                    onPhase?.invoke("Done", 1f)
                    BackupResult(target, null, note)
                } else {
                    if (hadPrevious) previous.renameTo(target)
                    BackupResult(null, "Cannot move the new archive into place")
                }
            }
        } catch (e: Exception) {
            Log.w("DistroInstaller", "Backup of $distroName failed", e)
            BackupResult(null, e.message ?: e.javaClass.simpleName)
        } finally {
            partial.delete()
        }
    }

    fun uninstall(distroName: String) {
        getRootfsDir(distroName).deleteRecursively()
        File(context.filesDir, "installed/$distroName").delete()
        File(tarballDir(), "$distroName.tar.xz").delete()
        File(tarballDir(), "$distroName.tar.xz.part").delete()
        File(context.cacheDir, "${distroName}.tar.xz").delete()
        clearSizeCache(distroName)
    }

    /**
     * Removes a distro without blocking the caller. Deleting a multi-GB rootfs
     * walks hundreds of thousands of files and reliably ANRs on the main thread.
     */
    fun uninstallAsync(distroName: String, onDone: () -> Unit) {
        ioExecutor.execute {
            try {
                uninstall(distroName)
            } catch (_: Throwable) {
            }
            onDone()
        }
    }

    fun detectDistro(rootfsDir: File): String {
        val osRelease = try { File(rootfsDir, "etc/os-release").readText() } catch (_: Exception) { "" }
        return when {
            osRelease.contains("Alpine", ignoreCase = true) -> "alpine"
            osRelease.contains("Ubuntu", ignoreCase = true) -> "ubuntu"
            osRelease.contains("Kali", ignoreCase = true) -> "kali"
            osRelease.contains("Debian", ignoreCase = true) -> "debian"
            File(rootfsDir, "etc/fedora-release").exists() || osRelease.contains("Fedora", ignoreCase = true) -> "fedora"
            osRelease.contains("Void", ignoreCase = true) -> "void"
            osRelease.contains("Manjaro", ignoreCase = true) -> "manjaro"
            osRelease.contains("Arch Linux", ignoreCase = true) -> "arch"
            osRelease.contains("Rocky Linux", ignoreCase = true) -> "rocky"
            osRelease.contains("AlmaLinux", ignoreCase = true) -> "almalinux"
            osRelease.contains("openSUSE", ignoreCase = true) -> "opensuse"
            File(rootfsDir, "etc/debian_version").exists() -> "debian"
            else -> "unknown"
        }
    }

    private fun createDeviceNodes(rootfs: File) {
        val devDir = File(rootfs, "dev")
        devDir.mkdirs()
        for (dev in listOf("null", "zero", "random", "urandom")) {
            val f = File(devDir, dev)
            if (!f.exists()) {
                try {
                    f.writeText("")
                } catch (_: Exception) {}
            }
        }
    }
}
