package com.pokevault.core

/** Una línea de texto leída por el OCR. [top] es la posición vertical relativa (0 arriba, 1 abajo) dentro de la carta, o null si no se conoce. */
data class OcrLine(val text: String, val top: Float? = null)

enum class CardKind { POKEMON, TRAINER, ENERGY }

/** Lo que se ha podido leer de una carta en un fotograma. */
data class CardHints(
    val name: String? = null,
    val hp: Int? = null,
    /** Número de la carta dentro de la colección, normalizado (sin ceros a la izquierda): "25", "TG17", "SWSH050" -> "SWSH50". */
    val number: String? = null,
    /** Total impreso tras la barra ("198" en "025/198"), normalizado. */
    val total: String? = null,
    val kind: CardKind = CardKind.POKEMON,
) {
    val isEmpty: Boolean get() = name == null && hp == null && number == null
}

object OcrParser {

    private val trainerWords = Regex(
        "\\b(ENTRENADOR|TRAINER|PARTIDARIO|SUPPORTER|OBJETO|ITEM|ESTADIO|STADIUM|HERRAMIENTA|TOOL)\\b",
        RegexOption.IGNORE_CASE
    )
    private val energyWords = Regex("\\b(ENERG[IÍ]A|ENERGY)\\b", RegexOption.IGNORE_CASE)

    // Palabras de cabecera que nunca son el nombre.
    private val noisePrefix = Regex(
        "^(b[aá]sico|basic|fase\\s*[12]?|stage\\s*[12]?|etapa\\s*[12]?|evoluciona\\s+de\\b.*|evolves\\s+from\\b.*|" +
            "entrenador|trainer|partidario|supporter|objeto|item|estadio|stadium|herramienta\\s+pok[eé]mon|pok[eé]mon\\s+tool|" +
            "energ[ií]a\\s+b[aá]sica|basic\\s+energy|energ[ií]a\\s+especial|special\\s+energy|tera|regla|rule)\\b\\s*",
        RegexOption.IGNORE_CASE
    )
    private val noiseWhole = Regex(
        "^(pok[eé]mon|ps|hp|debilidad|weakness|resistencia|resistance|retirada|retreat|ataque|attack|da[ñn]o|damage|" +
            "illus\\.?.*|ilus\\.?.*|habilidad|ability|vmax|vstar|gigamax|ex|v|gx)$",
        RegexOption.IGNORE_CASE
    )

    private val hpRegex = Regex("(?:\\b(?:PS|P5|HP|H P)\\s*(\\d{2,3})\\b)|(?:\\b(\\d{2,3})\\s*(?:PS|P5|HP)\\b)", RegexOption.IGNORE_CASE)

    // "025/198", "TG17/TG30", "SV049/SV094", "GG35/GG70", "185/172"
    private val numberRegex = Regex("(?<![A-Za-z0-9])([A-Za-z]{0,4}\\s?[0-9OolI]{1,3}[a-z]?)\\s*/\\s*([A-Za-z]{0,4}[0-9OolI]{1,3})(?![0-9])")
    // Promos sin barra: "SWSH050", "SVP 085", "SM60", "XY120", "BW95"
    private val promoRegex = Regex("\\b(SWSH|SVP|SM|XY|BW|DP|HGSS)\\s?(\\d{2,3})\\b", RegexOption.IGNORE_CASE)

    private val suffixRegex = Regex("\\b(VMAX|VSTAR|V-UNI[OÓ]N|V|GX|EX|ex|BREAK|LV\\.X)\\b")

    fun parse(lines: List<OcrLine>): CardHints {
        val all = lines.filter { it.text.isNotBlank() }
        if (all.isEmpty()) return CardHints()
        val topLines = all.filter { it.top == null || it.top <= 0.30f }
        val topText = topLines.joinToString("\n") { it.text }
        val kind = when {
            trainerWords.containsMatchIn(topText) -> CardKind.TRAINER
            energyWords.containsMatchIn(topText) && !hpRegex.containsMatchIn(topText) -> CardKind.ENERGY
            else -> CardKind.POKEMON
        }

        val bottom = all.filter { it.top == null || it.top >= 0.70f }
        val num = findNumber(bottom)
        return CardHints(
            name = findName(topLines.ifEmpty { all }),
            hp = findHp(topLines.ifEmpty { all }) ?: findHp(all),
            number = num?.first,
            total = num?.second,
            kind = kind,
        )
    }

    fun findHp(lines: List<OcrLine>): Int? {
        for (line in lines) {
            for (m in hpRegex.findAll(line.text)) {
                val v = (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull() ?: continue
                if (v in 30..400 && v % 10 == 0) return v
            }
        }
        return null
    }

    fun findNumber(lines: List<OcrLine>): Pair<String, String?>? {
        for (line in lines.reversed()) {
            for (m in numberRegex.findAll(line.text)) {
                val a = normalizeNumber(fixDigits(m.groupValues[1]))
                val b = normalizeNumber(fixDigits(m.groupValues[2]))
                if (a.isEmpty() || b.isEmpty()) continue
                val aNum = a.toIntOrNull()
                val bNum = b.toIntOrNull()
                // Evitar confusiones con daño o fechas: el total de una colección tiene al menos 2 cifras.
                if (bNum != null && bNum < 10) continue
                if (aNum != null && aNum == 0) continue
                return a to b
            }
            promoRegex.find(line.text)?.let { m ->
                return normalizeNumber(m.groupValues[1].uppercase() + m.groupValues[2]) to null
            }
        }
        return null
    }

    /** Corrige letras que el OCR confunde con cifras dentro de la parte numérica. */
    private fun fixDigits(raw: String): String {
        val s = raw.replace(" ", "")
        val prefix = s.takeWhile { it.isLetter() && it !in "OolI" }
        val rest = s.drop(prefix.length)
        // Si el prefijo es una letra suelta seguida de cifras (p. ej. "O25"), probablemente era un 0.
        val fixedRest = rest.map {
            when (it) {
                'O', 'o' -> '0'
                'l', 'I' -> '1'
                else -> it
            }
        }.joinToString("")
        return prefix + fixedRest
    }

    /** "025" -> "25", "tg07" -> "TG7", "SV049" -> "SV49", "25a" -> "25A". */
    fun normalizeNumber(raw: String): String {
        val s = raw.trim().uppercase().replace(" ", "")
        val m = Regex("^([A-Z]*)(\\d+)([A-Z]?)$").find(s) ?: return s
        val digits = m.groupValues[2].trimStart('0').ifEmpty { "0" }
        return m.groupValues[1] + digits + m.groupValues[3]
    }

    fun findName(lines: List<OcrLine>): String? {
        for (line in lines.take(6)) {
            val candidate = cleanName(line.text) ?: continue
            return candidate
        }
        return null
    }

    fun cleanName(raw: String): String? {
        var s = raw.trim()
        // Quitar cabeceras ("BÁSICO", "Fase 1", "Evoluciona de ...") aunque vengan pegadas al nombre.
        repeat(3) { s = noisePrefix.replace(s, "").trim() }
        // Quitar PS y números.
        s = hpRegex.replace(s, " ")
        s = s.replace(Regex("\\d+"), " ")
        s = s.replace(Regex("[^\\p{L}\\s'’.\\-]"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        // Quitar letras sueltas al principio (restos de iconos).
        s = s.replace(Regex("^(\\p{L}{1,2}\\s+)(?=\\p{Lu})"), "").trim()
        if (s.length < 3) return null
        if (noiseWhole.matches(s)) return null
        val words = s.split(" ")
        if (words.size > 5) return null
        val letters = s.count { it.isLetter() }
        if (letters < 3) return null
        val vowels = s.count { it.lowercaseChar() in "aeiouáéíóúü" }
        if (vowels == 0) return null
        if (Regex("(\\p{L})\\1\\1").containsMatchIn(s)) return null
        return fixSuffixCase(s)
    }

    /** Las cartas modernas usan "ex" en minúscula; V, VMAX, VSTAR y GX van en mayúsculas. */
    private fun fixSuffixCase(s: String): String = suffixRegex.replace(s) { m ->
        when (m.value.uppercase()) {
            "EX" -> m.value // se respeta lo leído: "ex" moderno o "EX" antiguo
            else -> m.value.uppercase()
        }
    }

    /** Nombre sin sufijos, útil para buscar ("Charizard ex" -> "Charizard"). */
    fun baseName(name: String): String =
        suffixRegex.replace(name, "").replace(Regex("\\s+"), " ").trim().trimEnd('-').trim()
}
