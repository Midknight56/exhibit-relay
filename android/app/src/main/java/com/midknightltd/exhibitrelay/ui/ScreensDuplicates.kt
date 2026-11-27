package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.logic.ObjectRecord
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.launch

@Composable
internal fun DuplicatesScreen(core: Core, nav: NavState) {
    val ws by core.workspace.collectAsState()
    val jobs by remember(core) { core.env.jobStore.observe() }.collectAsState(initial = emptyList())
    val rows = remember(ws) { ws.registerRecords() }
    val records = rows.objects.associateBy { it.id }
    val groups = remember(rows) { core.registerDuplicates(rows) }
    val candidates = core.registerPairs(jobs, ws)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    var activeGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var activePanel by rememberSaveable { mutableStateOf(DuplicatePanel.Renumber) }

    val matches = buildList {
        for (group in groups) {
            val pair = group.object_ids.mapNotNull(records::get)
            val heading = S(if (group.kind == "exact") "duplicates.exact" else "duplicates.near")
            add(DuplicateMatch("number:${group.object_ids.joinToString(",")}", pair, heading, needsDistinctNumbers = true))
        }
        for (candidate in candidates) {
            val pair = listOfNotNull(records[candidate.a], records[candidate.b])
            add(DuplicateMatch("candidate:${candidate.a},${candidate.b}", pair, S("duplicates.candidate"),
                proof = candidate.left to candidate.right))
        }
    }.filter { it.records.size >= 2 }
    // Keep each group's choices even when its fields close.
    val drafts = matches.associate { match ->
        val draft = key(match.id) { rememberDuplicateDraft(match.records) }
        match.id to draft
    }
    val activeDraft = activeGroup?.let(drafts::get)
    if (activeGroup != null && activeDraft == null) SideEffect { activeGroup = null }
    val bottom: (@Composable () -> Unit)? = if (activeDraft == null) null else {
        {
            val merging = activePanel == DuplicatePanel.Merge
            RegisterButton(S("common.save"), primary = true, enabled = merging || activeDraft.replacement.value.isNotBlank()) {
                activeDraft.failed.value = if (merging) {
                    !core.mergeObjects(activeDraft.keep.value, activeDraft.other.value)
                } else {
                    !core.renumberObject(activeDraft.other.value, activeDraft.replacement.value)
                }
            }
        }
    }

    ScreenFrame(title = S("duplicates.title"), onBack = { nav.back() }, bottom = bottom) {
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
        for (match in matches) key(match.id) {
            val panel = activePanel.takeIf { activeGroup == match.id }
            DuplicateActions(core, nav, match, drafts.getValue(match.id), panel) { next ->
                activeGroup = match.id.takeIf { next != null }
                if (next != null) activePanel = next
            }
        }
        issue?.let { ErrorLine(registerReason(it)) }
    }
}

private enum class DuplicatePanel { Merge, Renumber }

private data class DuplicateMatch(
    val id: String,
    val records: List<ObjectRecord>,
    val heading: String,
    val proof: Pair<String, String>? = null,
    val needsDistinctNumbers: Boolean = false,
)

private class DuplicateDraft(
    val keep: MutableState<String>,
    val other: MutableState<String>,
    val replacement: MutableState<String>,
    val failed: MutableState<Boolean>,
)

@Composable
private fun rememberDuplicateDraft(records: List<ObjectRecord>): DuplicateDraft = DuplicateDraft(
    keep = rememberSaveable { mutableStateOf(records.first().id) },
    other = rememberSaveable { mutableStateOf(records[1].id) },
    replacement = rememberSaveable { mutableStateOf("") },
    failed = rememberSaveable { mutableStateOf(false) },
)

@Composable
private fun DuplicateActions(
    core: Core, nav: NavState, match: DuplicateMatch, draft: DuplicateDraft,
    panel: DuplicatePanel?, onPanel: (DuplicatePanel?) -> Unit,
) {
    val records = match.records
    var keep by draft.keep
    var other by draft.other
    var replacement by draft.replacement
    var failed by draft.failed
    CardBox(Modifier.testTag("duplicate-card")) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.gap)) {
            SectionTitle(match.heading)
            match.proof?.let { (left, right) ->
                RegisterText(left)
                RegisterText(right)
            }
            StrungTags(records.map { it.number to it.name }) { i -> nav.to(Screen.ObjectDetail(records[i].id)) }
            ButtonRow {
                RegisterButton(S("duplicates.keep")) {
                    failed = !core.keepDuplicates(records.map { it.id })
                    if (!failed && match.needsDistinctNumbers) onPanel(DuplicatePanel.Renumber)
                }
                ActionButton(S("duplicates.merge"), primary = false, icon = "call_merge") {
                    onPanel(DuplicatePanel.Merge.takeUnless { it == panel })
                }
            }
            RegisterButton(S("duplicates.renumber")) { onPanel(DuplicatePanel.Renumber.takeUnless { it == panel }) }
        }
    }
    if (panel != null) {
        val merging = panel == DuplicatePanel.Merge
        if (merging) {
            DuplicateRecordPicker(S("common.keep"), keep, records) {
                keep = it
                if (other == keep) other = records.first { row -> row.id != keep }.id
            }
        }
        DuplicateRecordPicker(S("history.record"), other, records.filterNot { merging && it.id == keep }) { other = it }
        if (!merging) {
            HintField(label = S("duplicates.new_number"), value = replacement, placeholder = "", onValueChange = { replacement = it })
        }
    }
    if (failed) ErrorLine(S("setup.save_failed"))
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
