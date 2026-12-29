package com.pokevault.scanner.data

import android.content.Context
import com.pokevault.core.Catalog
import com.pokevault.core.CatalogCard
import com.pokevault.core.SetCount
import com.pokevault.scanner.net.TcgdexClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Lista de todas las cartas guardada en el móvil. Se descarga una vez y se renueva cada semana,
 * para que las colecciones nuevas también se reconozcan. Si se borra, se vuelve a descargar.
 */
class CatalogStore(context: Context, private val api: TcgdexClient) {

    private val dir = File(context.filesDir, "catalog").apply { mkdirs() }
    private val countsFile get() = File(dir, "sets.json")
    private fun cardsFile(lang: String) = File(dir, "cards-$lang.json")

    val isOld: Boolean
        get() = System.currentTimeMillis() - countsFile.lastModified() > 7L * 24 * 3600 * 1000

    /** Lo guardado, o null si aún no se ha descargado. [langs]: primero el idioma preferido. */
    suspend fun load(langs: List<String>): Catalog? = withContext(Dispatchers.IO) {
        runCatching {
            val counts = JSONObject(countsFile.readText()).let { o ->
                o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { SetCount(it.getInt(0), it.getInt(1)) } }
            }
            val cards = langs.flatMap { lang -> api.parseBriefs(cardsFile(lang).readText()).map { CatalogCard(it, lang) } }
            if (cards.isEmpty()) null else Catalog(cards, counts)
        }.getOrNull()
    }

    /** Descarga la lista. Lanza una excepción si no hay conexión y deja lo anterior como estaba. */
    suspend fun download() = withContext(Dispatchers.IO) {
        val texts = listOf("es", "en").associateWith { api.allCardsJson(it) }
        check(texts.values.all { it.trimStart().startsWith("[") }) { "Lista de cartas no válida" }
        val counts = JSONObject()
        // El inglés va primero porque tiene todas las colecciones; se guardan de la más antigua a la más nueva.
        for (lang in listOf("en", "es")) api.sets(lang).reversed().forEach { counts.put(it.id, org.json.JSONArray(listOf(it.official, it.total))) }
        check(counts.length() > 0) { "Lista de colecciones no válida" }
        texts.forEach { (lang, t) -> replace(cardsFile(lang), t) }
        replace(countsFile, counts.toString())
    }

    private fun replace(f: File, text: String) {
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeText(text)
        f.delete()
        check(tmp.renameTo(f))
    }
}
