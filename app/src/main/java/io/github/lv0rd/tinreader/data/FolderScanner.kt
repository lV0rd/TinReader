package io.github.lv0rd.tinreader.data

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.lv0rd.tinreader.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class ScanResult(val found: Int, val added: Int, val failed: Int, val addedIds: List<Long> = emptyList())

/**
 * Scans folders the user picked (and all their subfolders) for books, and adds new ones to the library.
 * Books are read in place through Android's storage access framework: nothing is copied.
 */
class FolderScanner(private val context: Context, private val container: AppContainer) {

    private val extensions = setOf("epub", "pdf")
    private val scanLock = Mutex()

    private data class FoundFile(val uri: Uri, val name: String)

    /** Adds a picked folder, keeps permission to read it across restarts, and scans it. */
    suspend fun addFolder(treeUri: Uri, onProgress: (String) -> Unit): ScanResult {
        context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val name = folderName(treeUri)
        container.db.folderDao().insert(LibraryFolder(treeUri = treeUri.toString(), name = name))
        return scan(listOf(treeUri), onProgress)
    }

    /** Rescans every saved folder for books added since last time. */
    suspend fun rescanAll(onProgress: (String) -> Unit): ScanResult {
        val readable = context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        val folders = container.db.folderDao().getAll().filter { it.treeUri in readable }
        return scan(folders.map { Uri.parse(it.treeUri) }, onProgress)
    }

    /** Removes a folder and the books that came from it (your files are untouched). */
    suspend fun removeFolder(folder: LibraryFolder) {
        val treeUri = Uri.parse(folder.treeUri)
        val prefix = DocumentsContract.buildDocumentUriUsingTree(treeUri, "").toString()
        container.db.bookDao().inFolder(prefix).forEach { container.importer.forget(it) }
        container.db.folderDao().delete(folder)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private suspend fun scan(trees: List<Uri>, onProgress: (String) -> Unit): ScanResult = scanLock.withLock {
        withContext(Dispatchers.IO) {
            onProgress(tr(R.string.looking_for_books))
            val found = trees.flatMap { runCatching { listBooks(it) }.getOrDefault(emptyList()) }
                .distinctBy { it.uri.toString() }

            val known = container.db.bookDao().sourceUris().toHashSet()
            val toAdd = found.filter { it.uri.toString() !in known && !container.importer.isExcluded(it.uri.toString()) }
            if (toAdd.isEmpty()) return@withContext ScanResult(found.size, 0, 0)

            // Open a few books at a time: fast, without flooding memory on big libraries.
            val permits = Semaphore(3)
            val counter = Mutex()
            var done = 0
            var added = 0
            var failed = 0
            val addedIds = mutableListOf<Long>()
            coroutineScope {
                toAdd.map { file ->
                    async {
                        permits.withPermit {
                            val book = container.importer.importInPlace(file.uri, file.name).getOrNull()
                            counter.withLock {
                                done++
                                if (book != null) { added++; addedIds += book.id } else failed++
                                onProgress(tr(R.string.adding_books_n_of, done, toAdd.size))
                            }
                        }
                    }
                }.awaitAll()
            }
            ScanResult(found.size, added, failed, addedIds)
        }
    }

    /** Walks a folder tree (skipping hidden folders) and returns every EPUB/PDF in it. */
    private fun listBooks(treeUri: Uri): List<FoundFile> {
        val result = mutableListOf<FoundFile>()
        val stack = ArrayDeque<String>().apply { add(DocumentsContract.getTreeDocumentId(treeUri)) }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        while (stack.isNotEmpty()) {
            val parentId = stack.removeLast()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            context.contentResolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!name.startsWith(".")) stack.add(id)
                    } else if (name.substringAfterLast('.', "").lowercase() in extensions ||
                        mime == "application/epub+zip" || mime == "application/pdf"
                    ) {
                        result += FoundFile(DocumentsContract.buildDocumentUriUsingTree(treeUri, id), name)
                    }
                }
            }
        }
        return result
    }

    private fun folderName(treeUri: Uri): String {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        return context.contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast(':').ifBlank { tr(R.string.from_folder) }
    }
}
