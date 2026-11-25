package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.logic.ObjectRecord
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.launch

@Composable
internal fun DuplicatesScreen(core: Core, nav: NavState) {
    val ws by core.workspace.collectAsState()
    val jobs by remember(core) { core.env.jobStore.observe() }.collectAsState(initial = emptyList())
    val records = remember(ws) { ws.registerRecords() }.objects.associateBy { it.id }
    val groups = remember(ws) { core.registerDuplicates() }
    val candidates = core.registerPairs(jobs)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }

    ScreenFrame(title = S("duplicates.title"), onBack = { nav.back() }) {
        if (groups.isEmpty() && candidates.isEmpty()) RegisterText(S("duplicates.empty"))
        if (records.values.count { it.status == "approved" } >= 2) {
            RegisterButton(S("up.feature_f5_pairs"), enabled = !busy) {
                busy = true
                issue = null
                scope.launch {
                    try {
                        if (core.compareBatch() == null) issue = "reason.pairs_refused"
                    } finally { busy = false }
                }
            }
            val latest = jobs.filter { it.kind == F5 && it.payloadRef == ws.record?.id }.maxByOrNull { it.createdAt }
            when (latest?.status) {
                JobStatus.WAITING, JobStatus.WAITING_QUOTA -> RegisterText(S("ledger.waiting"))
                JobStatus.RUNNING -> ReadingMark()
                JobStatus.FAILED, JobStatus.BLOCKED -> ErrorLine(S("reason.pairs_refused"))
                else -> Unit
            }
        }
        if (groups.isNotEmpty()) SectionTitle(S("duplicates.groups"))
        for (group in groups) key(group.object_ids) {
            val pair = group.object_ids.mapNotNull(records::get)
            DuplicateActions(core, nav, pair, if (group.kind == "exact") S("duplicates.exact") else S("duplicates.near"),
                needsDistinctNumbers = true)
        }
        for (candidate in candidates) key(candidate.a, candidate.b) {
            val pair = listOfNotNull(records[candidate.a], records[candidate.b])
            DuplicateActions(core, nav, pair, S("duplicates.candidate"), candidate.left to candidate.right)
        }
        issue?.let { ErrorLine(registerReason(it)) }
    }
}

@Composable
private fun DuplicateActions(
    core: Core, nav: NavState, records: List<ObjectRecord>, heading: String,
    proof: Pair<String, String>? = null,
    needsDistinctNumbers: Boolean = false,
) {
    if (records.size < 2) return
    var keep by rememberSaveable { mutableStateOf(records.first().id) }
    var other by rememberSaveable { mutableStateOf(records[1].id) }
    var replacement by rememberSaveable { mutableStateOf("") }
    var renumber by rememberSaveable { mutableStateOf(false) }
    var merge by rememberSaveable { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    CardBox {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.gap)) {
            SectionTitle(heading)
            // As on web: the two quotes first, then the similar tags on one string; a tag opens its record.
            if (proof != null) {
                RegisterText(proof.first)
                RegisterText(proof.second)
            }
            StrungTags(records.map { it.number to it.name }) { i -> nav.to(Screen.ObjectDetail(records[i].id)) }
            RegisterButton(S("duplicates.keep")) {
                failed = !core.keepDuplicates(records.map { it.id })
                if (!failed && needsDistinctNumbers) {
                    renumber = true
                    merge = false
                }
            }
            RegisterButton(S("duplicates.merge")) { merge = !merge; renumber = false }
            RegisterButton(S("duplicates.renumber")) { renumber = !renumber; merge = false }
            if (merge || renumber) {
                if (merge) DuplicateRecordPicker(S("common.keep"), keep, records) {
                    keep = it
                    if (other == keep) other = records.first { row -> row.id != keep }.id
                }
                DuplicateRecordPicker(S("history.record"), other, records.filterNot { merge && it.id == keep }) { other = it }
                if (renumber) HintField(label = S("duplicates.new_number"), value = replacement, placeholder = "",
                    onValueChange = { replacement = it })
                RegisterButton(S("common.save"), primary = true, enabled = merge || replacement.isNotBlank()) {
                    failed = if (merge) !core.mergeObjects(keep, other) else !core.renumberObject(other, replacement)
                }
            }
            if (failed) ErrorLine(S("setup.save_failed"))
        }
    }
}

@Composable
private fun DuplicateRecordPicker(title: String, current: String, records: List<ObjectRecord>, onChange: (String) -> Unit) {
    val record = records.firstOrNull { it.id == current }
    RegisterPicker(
        title = title,
        current = current,
        options = records.map { it.id to (it.number + " · " + it.name) },
        recordValue = record?.let { it.number to it.name },
        onChange = onChange,
    )
}
