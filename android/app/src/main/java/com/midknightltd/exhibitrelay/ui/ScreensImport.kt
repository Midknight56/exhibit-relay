package com.midknightltd.exhibitrelay.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.importRegisterCsv
import com.midknightltd.exhibitrelay.data.previewRegisterCsv
import com.midknightltd.exhibitrelay.logic.CsvColumns
import com.midknightltd.exhibitrelay.logic.CsvImport
import com.midknightltd.exhibitrelay.logic.csvHeaders
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ImportScreen(core: Core, nav: NavState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var csv by remember { mutableStateOf<String?>(null) }
    var columns by remember { mutableStateOf(CsvColumns(0, 1)) }
    val headers = remember(csv) { csv?.let(::csvHeaders).orEmpty() }
    var preview by remember { mutableStateOf<CsvImport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val text = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.use(::readCsvFile) }.getOrNull()
                }
                csv = text
                preview = null
                imported = false
                error = if (text == null) "reason.malformed_csv" else null
                if (text != null) {
                    val names = csvHeaders(text)
                    fun index(name: String) = names.indexOfFirst { it.trim().equals(name, true) }.takeIf { it >= 0 }
                    columns = CsvColumns(index("number") ?: 0, index("name") ?: 1, index("description"), index("place"))
                }
            } finally { busy = false }
        }
    }
    ScreenFrame(title = S("import.title"), onBack = { nav.back() }) {
        RegisterButton(S("import.choose_csv"), primary = true, enabled = !busy) {
            open.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        }
        if (busy) ReadingMark()
        val text = csv
        if (text == null) {
            if (!busy && error == null) RegisterText(S("import.empty"))
        } else {
            SectionTitle(S("import.column_map"))
            val fields = headers.mapIndexed { index, header ->
                index to header.ifBlank { S("import.row", "row" to index + 1) }
            }
            val optional = listOf(null to S("import.no_column")) + fields
            RegisterPicker(S("csv.column.number"), columns.number, fields) {
                columns = columns.copy(number = it); preview = null; imported = false
            }
            RegisterPicker(S("csv.column.name"), columns.name, fields) {
                columns = columns.copy(name = it); preview = null; imported = false
            }
            RegisterPicker(S("csv.column.description"), columns.description, optional) {
                columns = columns.copy(description = it); preview = null; imported = false
            }
            RegisterPicker(S("csv.column.place"), columns.place, optional) {
                columns = columns.copy(place = it); preview = null; imported = false
            }
            RegisterButton(S("import.preview"), enabled = !busy) {
                preview = core.previewRegisterCsv(text, columns)
            }
            preview?.let { result ->
                RegisterText(S("import.ready_count", "count" to result.good.size))
                RegisterText(S("import.bad_count", "count" to result.bad.size))
                for (bad in result.bad) {
                    AdaptiveTableRow(S("import.row", "row" to bad.line), registerReason(bad.reason))
                }
                RegisterButton(S("import.run"), primary = true, enabled = !busy && !imported && result.good.isNotEmpty()) {
                    val saved = core.importRegisterCsv(text, columns)
                    imported = saved != null
                    error = if (saved == null) "setup.save_failed" else null
                    if (saved != null) preview = saved
                }
                if (imported) RegisterButton(S("register.title")) { nav.to(Screen.Register()) }
                for (row in result.good) AdaptiveTableRow(row.number, row.name)
            }
        }
        error?.let { ErrorLine(registerReason(it)) }
    }
}

private fun readCsvFile(input: InputStream): String? {
    val max = 8 * 1024 * 1024
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val size = input.read(buffer)
        if (size < 0) break
        if (output.size() + size > max) return null
        output.write(buffer, 0, size)
    }
    return output.toByteArray().decodeToString(throwOnInvalidSequence = true)
}
