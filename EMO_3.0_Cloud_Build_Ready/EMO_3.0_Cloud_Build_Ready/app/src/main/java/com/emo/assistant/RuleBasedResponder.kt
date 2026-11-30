package com.emo.assistant

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RuleBasedResponder(private val memory: MemoryDatabase) {
    fun respond(raw: String, language: AppLanguage): String? {
        val input = raw.trim()
        if (input.isBlank()) return null
        val lower = input.lowercase(Locale.ROOT)

        // Teach Mode is deliberately explicit so ordinary conversation is not silently saved.
        val learnPrefixes = listOf("learn this:", "remember that", "remember:", "remember this:")
        val prefix = learnPrefixes.firstOrNull { lower.startsWith(it) }
        if (prefix != null) {
            val fact = input.substring(prefix.length).trim().trimEnd('.', '!', ' ')
            if (fact.isBlank()) return if (language == AppLanguage.URDU) "براہِ کرم وہ بات بھی لکھیں جو آپ مجھے یاد کروانا چاہتے ہیں۔" else "Tell me what you'd like me to remember after the colon."
            val category = if (fact.contains("like", true) || fact.contains("love", true) || fact.contains("prefer", true)) "preference" else "other"
            val saved = memory.addMemory(fact, category)
            return if (saved) {
                if (language == AppLanguage.URDU) "ٹھیک ہے، میں یہ بات یاد رکھوں گا: $fact" else "Of course. I'll remember that $fact."
            } else {
                if (language == AppLanguage.URDU) "یہ بات پہلے ہی میری یادداشت میں موجود ہے۔" else "I already have that in my memory."
            }
        }

        val nameMatch = Regex("(?i)^my name is\\s+(.+)$").find(input)
        if (nameMatch != null) {
            val name = nameMatch.groupValues[1].trim().trimEnd('.', '!')
            val saved = memory.addMemory("My name is $name", "personal")
            return if (language == AppLanguage.URDU) {
                if (saved) "آپ سے مل کر خوشی ہوئی، $name۔ میں آپ کا نام یاد رکھوں گا۔" else "مجھے آپ کا نام پہلے سے یاد ہے، $name۔"
            } else if (saved) "Nice to meet you, $name. I'll remember your name." else "I already remember your name, $name."
        }
        val urduName = Regex("^میرا نام\\s+(.+?)\\s+ہے$").find(input)
        if (urduName != null) {
            val name = urduName.groupValues[1].trim()
            memory.addMemory("میرا نام $name ہے", "personal")
            return "آپ سے مل کر خوشی ہوئی، $name۔ میں آپ کا نام یاد رکھوں گا۔"
        }
        val urduLearn = listOf("یاد رکھیں:", "یاد رکھو:", "یہ یاد رکھیں:").firstOrNull { input.startsWith(it) }
        if (urduLearn != null) {
            val fact = input.removePrefix(urduLearn).trim()
            if (fact.isNotBlank()) {
                memory.addMemory(fact, "other")
                return "ٹھیک ہے، میں یہ بات یاد رکھوں گا۔"
            }
        }

        if (lower.startsWith("forget that ") || lower.startsWith("forget ") || lower.startsWith("clear memory:")) {
            val target = when {
                lower.startsWith("clear memory:") -> input.substringAfter(":").trim()
                lower.startsWith("forget that ") -> input.drop("forget that ".length).trim()
                else -> input.drop("forget ".length).trim()
            }
            val deleted = memory.deleteMemoryMatching(target)
            return if (language == AppLanguage.URDU) {
                if (deleted > 0) "میں نے یہ بات اپنی یادداشت سے مٹا دی ہے۔" else "مجھے اس سے ملتی ہوئی کوئی محفوظ بات نہیں ملی۔"
            } else if (deleted > 0) "I've removed that from my memory." else "I couldn't find a matching memory to remove."
        }
        if (input.startsWith("بھول جائیں") || input.startsWith("بھول جاؤ") || input.startsWith("مٹا دیں")) {
            val target = input.removePrefix("بھول جائیں").removePrefix("بھول جاؤ").removePrefix("مٹا دیں").trim()
            val deleted = if (target.isBlank()) 0 else memory.deleteMemoryMatching(target)
            return if (deleted > 0) "میں نے یہ بات اپنی یادداشت سے مٹا دی ہے۔" else "مجھے اس سے ملتی ہوئی کوئی محفوظ بات نہیں ملی۔"
        }

        val memories = memory.getMemories()
        if (lower.contains("what do you remember") || lower.contains("what do i remember") || lower == "my memories") {
            return if (memories.isEmpty()) {
                if (language == AppLanguage.URDU) "ابھی میں نے آپ کے بارے میں کچھ محفوظ نہیں کیا۔ مجھے سکھانے کے لیے ‘یاد رکھیں:’ کہیں۔" else "I haven't saved anything about you yet. Say ‘Remember that…’ to teach me."
            } else if (language == AppLanguage.URDU) {
                "مجھے یہ باتیں یاد ہیں: " + memories.take(8).joinToString("؛ ") { it.content }
            } else "Here's what I remember: " + memories.take(8).joinToString("; ") { it.content }
        }
        if (lower.contains("what is my name") || lower.contains("what's my name")) {
            val name = memories.firstOrNull { it.content.startsWith("My name is", true) }?.content?.substringAfter("My name is")?.trim()
            return if (language == AppLanguage.URDU) name?.let { "آپ کا نام $it ہے۔" } ?: "آپ نے ابھی اپنا نام نہیں بتایا۔"
            else name?.let { "Your name is $it." } ?: "You haven't told me your name yet."
        }
        if (lower.contains("what do i like") || lower.contains("what are my interests")) {
            val likes = memories.filter { it.category == "preference" || it.content.contains("like", true) || it.content.contains("love", true) }
            return if (language == AppLanguage.URDU) {
                if (likes.isEmpty()) "آپ نے ابھی اپنی پسند کے بارے میں کچھ محفوظ نہیں کروایا۔" else likes.take(6).joinToString("، ") { it.content }
            } else if (likes.isEmpty()) "I don't have any saved preferences yet. Tell me, ‘Remember that I like…’" else "You told me: " + likes.take(6).joinToString("; ") { it.content }
        }
        if (input.contains("مجھے کیا پسند ہے") || input.contains("میں کیا پسند کرتا ہوں") || input.contains("میں کیا پسند کرتی ہوں")) {
            val likes = memories.filter { it.category == "preference" }
            return if (likes.isEmpty()) "آپ نے ابھی اپنی پسند کے بارے میں کچھ محفوظ نہیں کروایا۔" else likes.take(6).joinToString("، ") { it.content }
        }
        if (input.contains("میرا نام کیا ہے")) {
            val englishName = memories.firstOrNull { it.content.startsWith("My name is", true) }?.content?.substringAfter("My name is")?.trim()
            val savedUrduName = memories.firstOrNull { it.content.startsWith("میرا نام") }?.content?.removePrefix("میرا نام")?.removeSuffix("ہے")?.trim()
            val name = savedUrduName ?: englishName
            return name?.let { "آپ کا نام $it ہے۔" } ?: "آپ نے ابھی اپنا نام نہیں بتایا۔"
        }
        if (input.contains("آپ کو کیا یاد ہے") || input.contains("تمہیں کیا یاد ہے")) {
            return if (memories.isEmpty()) "ابھی میری یادداشت خالی ہے۔ آپ کہیں: یاد رکھیں: ..." else memories.take(8).joinToString("؛ ") { it.content }
        }

        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
        return when {
            lower in listOf("hi", "hello", "hey", "hey emo", "hey emo!") -> if (language == AppLanguage.URDU) "السلام علیکم! میں EMO ہوں۔ آپ کیسے ہیں؟" else "Hello! I'm EMO. It's good to hear from you."
            lower.contains("how are you") -> if (language == AppLanguage.URDU) "میں بالکل ٹھیک ہوں، شکریہ۔ آپ کیسے ہیں؟" else "I'm doing well, thank you. How are you?"
            lower.contains("what is your name") || lower.contains("who are you") -> if (language == AppLanguage.URDU) "میرا نام EMO ہے۔ میں آپ کا آف لائن روبوٹ اسسٹنٹ ہوں۔" else "I'm EMO 3.0, your personal offline robot assistant."
            lower.contains("what time") || lower == "time" || lower.contains("وقت کیا ہے") -> if (language == AppLanguage.URDU) "ابھی وقت $time ہے۔" else "It's $time."
            lower.contains("today's date") || lower.contains("what is the date") || lower == "date" || lower.contains("آج کون سا دن") || lower.contains("آج کی تاریخ") -> if (language == AppLanguage.URDU) "آج $date ہے۔" else "Today is $date."
            lower in listOf("thank you", "thanks", "thank you emo") || input.contains("شکریہ") -> if (language == AppLanguage.URDU) "خوشی ہوئی! میں آپ کی مدد کے لیے حاضر ہوں۔" else "You're welcome. I'm always happy to help."
            lower in listOf("goodbye", "bye", "see you") || lower.contains("خدا حافظ") || lower.contains("الوداع") -> if (language == AppLanguage.URDU) "خدا حافظ! اپنا خیال رکھیے گا۔" else "Goodbye. Take care, and I'll be here when you need me."
            lower == "help" || lower.contains("what can you do") || input.contains("مدد") -> if (language == AppLanguage.URDU) "آپ مجھ سے سلام، وقت، تاریخ، تعارف اور محفوظ یادداشت کے بارے میں پوچھ سکتے ہیں۔ مزید گفتگو کے لیے Gemma ماڈل درآمد کریں۔" else "I can greet you, tell the time and date, remember facts, recall preferences, and forget saved memories. Import Gemma for open-ended offline conversation."
            lower.contains("tell me something interesting") -> if (language == AppLanguage.URDU) "آکٹوپس کے تین دل ہوتے ہیں، اور اس کا خون نیلا ہوتا ہے۔" else "An octopus has three hearts, and its blood is blue."
            input.contains("السلام علیکم") || input.contains("سلام") || lower == "ہیلو" -> "وعلیکم السلام! میں EMO ہوں۔ آپ کیسے ہیں؟"
            input.contains("آپ کیسے ہیں") || input.contains("تم کیسے ہو") -> "میں بالکل ٹھیک ہوں، شکریہ۔ آپ کیسے ہیں؟"
            input.contains("آپ کا نام کیا ہے") -> "میرا نام EMO ہے۔ میں آپ کا آف لائن روبوٹ اسسٹنٹ ہوں۔"
            input.contains("شکریہ") -> "خوشی ہوئی! میں آپ کی مدد کے لیے حاضر ہوں۔"
            input.contains("خدا حافظ") || input.contains("الوداع") -> "خدا حافظ! اپنا خیال رکھیے گا۔"
            else -> null
        }
    }

    fun fallback(language: AppLanguage): String = if (language == AppLanguage.URDU) {
        "میں ابھی بنیادی آف لائن موڈ میں ہوں۔ عام سوالات، وقت، تاریخ اور یادداشت میں مدد کر سکتا ہوں۔ کھلی گفتگو کے لیے Gemma ماڈل درآمد کریں۔"
    } else {
        "I'm in basic offline mode. I can handle common commands and remember facts. Import the Gemma model for more natural open-ended conversations."
    }
}
