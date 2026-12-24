package com.sappa.plume.agent.act

import com.sappa.plume.agent.core.Command
import com.sappa.plume.agent.core.Hearing
import com.sappa.plume.agent.core.OpenResolver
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

    /** The one of [texts], different hearings of one sentence, that makes most sense here. */
    fun best(texts: List<String>): String {
        if (texts.size < 2) return texts.firstOrNull().orEmpty()
        texts.firstOrNull { myWord(it) != null }?.let { return it }
        return Hearing(::parse, { who -> if (myWord(who) != null) 1.0 else Contacts.find(who, people).firstOrNull()?.score ?: 0.0 }) { OpenResolver(apps.all, apps::places).resolve(it) }.best(texts)
    }

    companion object {
        /** What the user taught it that [spoken] stands for. */
        fun myWord(spoken: String): String? =
            Store.words.map { it to Text.similarity(spoken, it.phrase) }.filter { it.second >= 0.88 }.maxByOrNull { it.second }?.first?.meaning
    }
}
