package com.starreader.app.core

import com.starreader.app.model.ReplaceRule

object TextCleaner {
    fun clean(raw: String, rules: List<ReplaceRule>): String {
        var text = raw.replace("\r\n", "\n").replace('\r', '\n')
        for (rule in rules) {
            if (!rule.enabled || rule.pattern.isBlank()) continue
            runCatching {
                text = Regex(rule.pattern, setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
                    .replace(text, rule.replacement)
            }
        }
        return text.lineSequence()
            .map { it.trimEnd() }
            .joinToString("\n")
            .trim('\n')
    }
}
