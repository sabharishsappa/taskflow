package com.sappa.plume.agent.act

import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.Parser
import com.sappa.plume.agent.core.Text
import com.sappa.plume.agent.data.Store

/** What a sentence means on this phone, given its apps, contacts and the user's own words. */
class Meaning(private val apps: Apps, private val people: List<Contact>) {
    fun parse(sentence: String): Command =
        Parser(isApp = { n -> apps.all.any { Text.norm(it.label) == n } }) { words -> nameLength(words) }.parse(sentence)

    private fun nameLength(words: List<String>): Int = Parser.nameLength(words, Contacts.SURE) { name ->
        if (myWord(name) != null) 1.0 else Contacts.find(name, people).firstOrNull()?.score ?: 0.0
    }

    companion object {
        /** What the user taught it that [spoken] stands for. */
        fun myWord(spoken: String): String? =
            Store.words.map { it to Text.similarity(spoken, it.phrase) }.filter { it.second >= 0.88 }.maxByOrNull { it.second }?.first?.meaning
    }
}
