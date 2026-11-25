package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.createRegister

@Composable
fun SetupScreen(core: Core, nav: NavState) {
    var name by rememberSaveable { mutableStateOf("") }
    val example = S("register_setup.pattern_example")
    var pattern by rememberSaveable { mutableStateOf(example) }
    var editingPattern by rememberSaveable { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val clean = name.trim()
    ScreenFrame(title = S("register_setup.title")) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.gap)) {
            HintField(label = S("register_setup.workspace_name"), value = name, onValueChange = { name = it; failed = false }, placeholder = S.nameHint())
            if (editingPattern) {
                HintField(label = S("register_setup.numbering_pattern"), value = pattern,
                    onValueChange = { pattern = it; failed = false }, placeholder = example)
            } else {
                RegisterButton(S("register_setup.numbering_pattern")) { editingPattern = true }
                RegisterText(pattern)
            }
            if (failed) ErrorLine(S("setup.save_failed"))
            ActionButton(
                text = S("register_setup.start"),
                primary = true,
                enabled = clean.codePointCount(0, clean.length) in 1..60 && pattern.isNotBlank(),
                onClick = {
                    if (core.createRegister(clean, pattern) || core.workspace.value.record != null) {
                        nav.replace(Screen.Main(MainTab.Home))
                    } else failed = true
                },
            )
        }
    }
}
