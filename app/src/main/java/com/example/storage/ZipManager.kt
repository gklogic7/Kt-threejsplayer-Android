package com.example.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipExtractResult(
    val extractedFiles: Int,
    val totalBytes: Long,
    val effectiveRoot: File
)

class ZipManager(private val context: Context) {

    fun extractZipStream(inputStream: InputStream, destDir: File): ZipExtractResult {
        destDir.mkdirs()
        val canonicalDest = destDir.canonicalPath
        var filesCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(16 * 1024)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/')
                // Skip macOS metadata clutter
                if (rawName.startsWith("__MACOSX/") || rawName.endsWith(".DS_Store")) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }
                val outFile = File(destDir, rawName)
                val canonicalOut = outFile.canonicalPath
                // Strict Zip-Slip containment check
                if (!canonicalOut.startsWith("$canonicalDest${File.separator}") && canonicalOut != canonicalDest) {
                    zis.closeEntry()
                    throw SecurityException("Blocked unsafe ZIP entry outside target folder: $rawName")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        var len: Int
                        while (zis.read(buffer).also { len = it } > 0) {
                            fos.write(buffer, 0, len)
                            totalBytes += len
                        }
                    }
                    filesCount++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // If archive contains a single top-level directory, unwrap it cleanly into destDir
        val topChildren = destDir.listFiles()?.filter { it.name != "__MACOSX" } ?: emptyList()
        if (topChildren.size == 1 && topChildren[0].isDirectory) {
            val singleSub = topChildren[0]
            singleSub.listFiles()?.forEach { child ->
                val moved = File(destDir, child.name)
                if (!moved.exists()) {
                    child.renameTo(moved)
                }
            }
            if (singleSub.listFiles().isNullOrEmpty()) {
                singleSub.delete()
            }
        }

        return ZipExtractResult(filesCount, totalBytes, destDir)
    }

    fun zipDirectoryToStream(sourceDir: File, outputStream: OutputStream, extraEntries: List<Pair<String, ByteArray>> = emptyList()) {
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val buffer = ByteArray(16 * 1024)
            sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(sourceDir).path.replace('\\', '/')
                zos.putNextEntry(ZipEntry(rel))
                FileInputStream(file).use { fis ->
                    var len: Int
                    while (fis.read(buffer).also { len = it } > 0) {
                        zos.write(buffer, 0, len)
                    }
                }
                zos.closeEntry()
            }
            for ((path, bytes) in extraEntries) {
                zos.putNextEntry(ZipEntry(path.trimStart('/')))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun zipSafTreeToStream(treeUri: Uri, outputStream: OutputStream, extraEntries: List<Pair<String, ByteArray>> = emptyList()) {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val buffer = ByteArray(16 * 1024)
            fun addDoc(dir: DocumentFile, prefix: String) {
                for (doc in dir.listFiles()) {
                    val name = doc.name ?: continue
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (doc.isDirectory) {
                        addDoc(doc, rel)
                    } else {
                        zos.putNextEntry(ZipEntry(rel))
                        context.contentResolver.openInputStream(doc.uri)?.use { input ->
                            var len: Int
                            while (input.read(buffer).also { len = it } > 0) {
                                zos.write(buffer, 0, len)
                            }
                        }
                        zos.closeEntry()
                    }
                }
            }
            addDoc(tree, "")
            for ((path, bytes) in extraEntries) {
                zos.putNextEntry(ZipEntry(path.trimStart('/')))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun zipAssetFolderToStream(assetRoot: String, outputStream: OutputStream, extraEntries: List<Pair<String, ByteArray>> = emptyList()) {
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            val buffer = ByteArray(16 * 1024)
            fun walk(prefix: String) {
                val path = if (prefix.isEmpty()) assetRoot.trimEnd('/') else "${assetRoot.trimEnd('/')}/$prefix"
                val list = context.assets.list(path) ?: return
                for (name in list) {
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    val full = "${assetRoot.trimEnd('/')}/$rel"
                    val sub = context.assets.list(full)
                    if (sub != null && sub.isNotEmpty()) {
                        walk(rel)
                    } else {
                        zos.putNextEntry(ZipEntry(rel))
                        context.assets.open(full).use { input ->
                            var len: Int
                            while (input.read(buffer).also { len = it } > 0) {
                                zos.write(buffer, 0, len)
                            }
                        }
                        zos.closeEntry()
                    }
                }
            }
            walk("")
            for ((path, bytes) in extraEntries) {
                zos.putNextEntry(ZipEntry(path.trimStart('/')))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }
}
