package com.taigashinohara.youryounokotae

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import java.io.InputStream
import java.io.OutputStream

/**
 * The Android half of "SSDにコピーして残す" (v0.17): an [EscapeDest] over
 * a Storage Access Framework document tree — the folder on an
 * external SSD / SD card the user picked in the OS folder picker.
 * SAF is the whole permission story: the app can touch exactly
 * the tree the user granted (persisted across restarts by the
 * activity), nothing else, and no storage permission is added.
 *
 * Implemented directly on DocumentsContract (framework API, no
 * extra dependency): children are listed by query, files are
 * created / deleted through the contract, and reads / writes go
 * through the ContentResolver like everything else in this app.
 *
 * Every operation fails softly (null / false) when the drive is
 * unplugged or the grant is gone; [EscapeEngine] turns that into
 * an honest failure line. Nothing here ever opens the ORIGINAL
 * for writing — the source side is the activity's plain
 * ContentResolver read stream.
 */
class SafEscapeDest(
    private val resolver: ContentResolver,
    private val treeUri: Uri,
) : EscapeDest {

    private val treeDocId: String? = try {
        DocumentsContract.getTreeDocumentId(treeUri)
    } catch (e: Exception) {
        null
    }

    private val treeDocUri: Uri? = treeDocId?.let {
        try {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, it)
        } catch (e: Exception) {
            null
        }
    }

    /** The picked folder's own row (name + flags), or null when
     *  the tree cannot be read at all — drive unplugged, grant
     *  revoked, provider gone. */
    private fun treeRow(): Pair<String?, Int>? {
        val doc = treeDocUri ?: return null
        return try {
            resolver.query(
                doc,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_FLAGS,
                ),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = if (c.isNull(0)) null else c.getString(0)
                    val flags = if (c.isNull(1)) 0 else c.getInt(1)
                    name to flags
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** The picked folder's display name, for the sheet's
     *  「コピー先：…」 line. Null when the tree cannot be read. */
    val label: String? get() = treeRow()?.first

    /** True when the destination can actually be written to right
     *  now: the folder still answers (the drive is attached) and
     *  its flags say this app may create children in it. Checked
     *  before a run starts, so an unplugged SSD stops the flow
     *  honestly at the door instead of failing file by file. */
    fun isAvailable(): Boolean {
        val row = treeRow() ?: return false
        return row.second and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0
    }

    override fun listByName(): Map<String, DestEntry>? {
        val docId = treeDocId ?: return null
        val children = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        } catch (e: Exception) {
            return null
        }
        return try {
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null, null, null,
            )?.use { c ->
                val out = LinkedHashMap<String, DestEntry>()
                while (c.moveToNext()) {
                    val childId = if (c.isNull(0)) continue else c.getString(0) ?: continue
                    val name = if (c.isNull(1)) continue else c.getString(1) ?: continue
                    val size = if (c.isNull(2)) 0L else c.getLong(2)
                    val mime = if (c.isNull(3)) null else c.getString(3)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    out[name] = DestEntry(uri.toString(), name, size)
                }
                out
            }
        } catch (e: Exception) {
            null
        }
    }

    override fun create(name: String): DestEntry? {
        val parent = treeDocUri ?: return null
        return try {
            // The MIME type follows the file's own extension, so
            // the provider does not append a second one; unknown
            // extensions fall back to a plain binary type.
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
            val created = DocumentsContract.createDocument(resolver, parent, mime, name)
                ?: return null
            // Some providers rename on collision despite the
            // engine's name choice; trust the document we got.
            DestEntry(created.toString(), name, 0L)
        } catch (e: Exception) {
            null
        }
    }

    override fun openRead(entry: DestEntry): InputStream? = try {
        resolver.openInputStream(Uri.parse(entry.ref))
    } catch (e: Exception) {
        null
    }

    override fun openWrite(entry: DestEntry): OutputStream? = try {
        // "wt": write + truncate. The file was just created empty
        // by this run, so truncating is a formality — and if a
        // provider handed back a non-empty file for some reason,
        // the copy still starts from zero and verification still
        // decides what counts.
        resolver.openOutputStream(Uri.parse(entry.ref), "wt")
    } catch (e: Exception) {
        null
    }

    override fun delete(entry: DestEntry): Boolean = try {
        DocumentsContract.deleteDocument(resolver, Uri.parse(entry.ref))
    } catch (e: Exception) {
        false
    }
}
