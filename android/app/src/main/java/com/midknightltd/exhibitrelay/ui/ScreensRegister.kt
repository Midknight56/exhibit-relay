package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.midknightltd.exhibitrelay.data.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RegisterScreen(core: Core, nav: NavState, reviewOnly: Boolean = false) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    var filter by rememberSaveable { mutableStateOf("") }
    var ready by remember { mutableStateOf<RestoreOut.Ready?>(null) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = if (reviewOnly) records.objects.filter { it.status != "approved" } else records.objects
    val rows = source.filter { row -> listOf(row.number, row.name, row.description).any { it.contains(filter.trim(), true) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val size = runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                        if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
                    }
                }.getOrNull() ?: 0L
                core.restoreCopy(size) { checkNotNull(resolver.openInputStream(uri)) }
            }
            ready = result as? RestoreOut.Ready
            issue = when (result) {
                RestoreOut.Bad -> "restore.bad"
                RestoreOut.TooBig -> "restore.too_big"
                is RestoreOut.Ready -> null
            }
        }
    }

    fun share(title: String, name: String, type: String, bytes: (java.io.OutputStream) -> Unit) {
        sharing = true
        issue = null
        scope.launch {
            try {
                if (!shareRegisterFile(context, title, name, type, bytes)) issue = "export.failed"
            } finally { sharing = false }
        }
    }

    ScreenFrame(title = S(if (reviewOnly) "workspace.records_in_review" else "register.title"), onBack = { nav.back() }) {
        // The board's order: Import, Locations and History as three buttons, then Filter (they wrap to full width at large text).
        if (!reviewOnly) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.gap), verticalArrangement = Arrangement.spacedBy(Tokens.gap)) {
            ToolButton(S("import.title"), "upload_file", { nav.to(Screen.Import) }, Modifier.weight(1f))
            ToolButton(S("locations.title"), "location_on", { nav.to(Screen.Places()) }, Modifier.weight(1f))
            ToolButton(S("history.title"), "history", { nav.to(Screen.History) }, Modifier.weight(1f))
        }
        HintField(label = S("register.filter"), value = filter, placeholder = "", onValueChange = { filter = it })
        if (!reviewOnly) {
            ListCard {
                FileRow(S("object.title"), next = true) { nav.to(Screen.ObjectDetail()) }
            }
            ListCard {
            FileRow(S("register.export_csv"), enabled = !sharing) {
                share(S("register.export_csv"), registerFilename(core, "csv"), "text/csv") { it.write(core.exportRegisterCsv(rows).toByteArray()) }
            }
            FileRow(S("register.export_json"), enabled = !sharing, divider = true) {
                share(S("register.export_json"), registerFilename(core, "json"), "application/json") { it.write(core.exportRegisterJson().toByteArray()) }
            }
            FileRow(S("register.export_pdf"), divider = true) {
                val title = S("register.title")
                val placeNames = records.places.associate { it.id to it.label }
                val text = buildString {
                    appendLine(ws.record?.name ?: title)
                    for (row in rows) {
                        appendLine()
                        appendLine(S("object.number_tag", "number" to row.number) + " · " + row.name)
                        if (row.description.isNotBlank()) appendLine(row.description)
                        placeNames[row.place_id]?.let(::appendLine)
                    }
                }
                if (printRegister(context, title, text)) core.telemetry.log("export", mapOf("format" to "pdf"))
                else issue = "setup.save_failed"
            }
            FileRow(S("register.save_copy"), enabled = !sharing, divider = true) {
                share(S("register.save_copy"), core.copyName(), "application/json") { core.copyArchive(it) }
            }
            }
            RegisterText(S("export.leaves"))
            ListCard { FileRow(S("register.open_copy")) { restore.launch(arrayOf("application/json", "text/plain")) } }
            if (sharing) ReadingMark()
            ready?.let { copy ->
                RegisterText(S("restore.ready", "date" to Format.date(copy.madeOn), "n" to copy.count))
                RegisterText(S("restore.kept"))
                RegisterButton(S("restore.open"), primary = true) {
                    if (core.openOlderWorkspace(copy.name)) nav.replace(Screen.Main())
                    else issue = "setup.save_failed"
                }
                RegisterButton(S("restore.keep")) { ready = null }
            }
        }
        issue?.let { ErrorLine(registerReason(it)) }
        when {
            source.isEmpty() -> RegisterText(S("register.empty"))
            rows.isEmpty() -> RegisterText(S("register.no_matches"))
            else -> {
                SectionTitle(S("register.rows"))
                // A ruled ledger, as on web: line 1 is the tag with its status, then the name and the details.
                Ledger {
                    rows.forEachIndexed { i, record ->
                        if (i > 0) LedgerRule()
                        LedgerRow(
                            number = record.number, name = record.name, status = registerStatus(record.status),
                            approved = record.status == "approved",
                            details = listOf(
                                S("field.description") to record.description,
                                S("object.location") to (records.places.find { it.id == record.place_id }?.label ?: S("object.no_location")),
                            ),
                        ) { nav.to(Screen.ObjectDetail(record.id)) }
                    }
                }
            }
        }
    }
}

private fun registerFilename(core: Core, extension: String) = "exhibit-relay-register-${core.today()}.$extension"

internal suspend fun shareRegisterFile(
    context: Context, title: String, name: String, mime: String, write: (java.io.OutputStream) -> Unit,
): Boolean {
    val file = withContext(Dispatchers.IO) {
        val directory = File(File(context.cacheDir, "export"), java.util.UUID.randomUUID().toString())
        runCatching {
            directory.mkdirs()
            File(directory, name).also { file -> file.outputStream().use(write) }
        }.onFailure { directory.deleteRecursively() }.getOrNull()
    } ?: return false
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.copies", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }.isSuccess
}

private fun printRegister(context: Context, title: String, text: String): Boolean = runCatching {
    val manager = context.getSystemService(PrintManager::class.java) ?: return false
    manager.print(title, RegisterPrint(context.applicationContext, title, text), PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
}.isSuccess

private class RegisterPrint(
    private val context: Context,
    private val title: String,
    private val text: String,
) : PrintDocumentAdapter() {
    private var attributes: PrintAttributes? = null

    private data class PageText(val layout: StaticLayout, val starts: List<Int>)

    private fun layout(rect: Rect): PageText {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, rect.width())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        val starts = mutableListOf(0)
        for (line in 1 until layout.lineCount) {
            if (layout.getLineBottom(line) - starts.last() > rect.height()) starts += layout.getLineTop(line)
        }
        return PageText(layout, starts)
    }

    override fun onLayout(
        oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback, extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        attributes = newAttributes
        val count = runCatching {
            val pdf = PrintedPdfDocument(context, newAttributes)
            try { layout(pdf.pageContentRect).starts.size } finally { pdf.close() }
        }.getOrElse { callback.onLayoutFailed(null); return }
        val info = PrintDocumentInfo.Builder(title).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(count).build()
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        val config = attributes ?: run { callback.onWriteFailed(null); return }
        val written = runCatching {
            val pdf = PrintedPdfDocument(context, config)
            try {
                val rect = pdf.pageContentRect
                val (layout, starts) = layout(rect)
                val ranges = mutableListOf<PageRange>()
                starts.forEachIndexed { index, top ->
                    if (cancellationSignal.isCanceled) {
                        callback.onWriteCancelled()
                        return
                    }
                    if (pages.none { index in it.start..it.end }) return@forEachIndexed
                    val page = pdf.startPage(index)
                    val bottom = starts.getOrElse(index + 1) { layout.height }
                    page.canvas.save()
                    page.canvas.clipRect(rect.left, rect.top, rect.right, rect.top + bottom - top)
                    page.canvas.translate(rect.left.toFloat(), (rect.top - top).toFloat())
                    layout.draw(page.canvas)
                    page.canvas.restore()
                    pdf.finishPage(page)
                    ranges += PageRange(index, index)
                }
                ParcelFileDescriptor.AutoCloseOutputStream(destination).use { pdf.writeTo(it) }
                ranges.toTypedArray()
            } finally { pdf.close() }
        }.getOrElse { callback.onWriteFailed(null); return }
        if (cancellationSignal.isCanceled) callback.onWriteCancelled()
        else callback.onWriteFinished(written)
    }
}
