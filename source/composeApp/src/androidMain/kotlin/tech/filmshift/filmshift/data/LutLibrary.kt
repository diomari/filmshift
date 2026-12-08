package tech.filmshift.filmshift.data

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tech.filmshift.filmshift.lut.CubeParser
import tech.filmshift.filmshift.lut.LutClassifier
import tech.filmshift.filmshift.model.LutId
import tech.filmshift.filmshift.render.LutHandle
import tech.filmshift.filmshift.render.RenderEngine
import java.io.File
import java.util.UUID

/** A .cube shipped inside the APK. Carries text, not a path — assets have none. */
data class BundledLut(val fileName: String, val text: String)

private fun String?.toLutCategory(): LutCategory = when (this) {
    "portrait" -> LutCategory.PORTRAIT
    else -> LutCategory.STANDARD
}

/**
 * The LUT shelf: the looks bundled with the app, plus whatever the user has
 * imported.
 *
 * User files are copied into filesDir so a revoked SAF grant or a deleted
 * download can't break an existing project. Built-ins are rebuilt from assets
 * on every launch and never persisted, which keeps a removed look from
 * lingering after an update. Both are parsed once per launch and handed to the
 * engine — the shader never re-parses.
 */
class LutLibrary internal constructor(
    root: File,
    private val engine: RenderEngine?,
    private val readUri: suspend (String) -> String,
    private val readBundled: suspend () -> List<BundledLut> = { emptyList() },
    private val thumbnailer: LutThumbnailer? = null
) : LutLibraryPort {

    constructor(context: Context, engine: RenderEngine) : this(
        root = context.filesDir,
        engine = engine,
        thumbnailer = LutThumbnailer.fromAssets(context),
        readUri = { uri ->
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(Uri.parse(uri))!!
                    .bufferedReader().use { it.readText() }
            }
        },
        readBundled = {
            withContext(Dispatchers.IO) {
                val names = runCatching { context.assets.list(BUNDLED_DIR) }
                    .getOrNull().orEmpty()
                    .filter { it.endsWith(".cube") }
                // .sorted() first, then the stable sort below: unlisted names
                // share a sort key, so without this they would keep whatever
                // order the asset manager happened to return.
                names.sorted().sortedBy { name ->
                    // Deliberate shelf order, not alphabetical — alphabetical
                    // would open on "Bleach Steel", the least forgiving look in
                    // the set. Anything not listed sorts after, by name.
                    SHELF_ORDER.indexOf(name.substringBeforeLast('.'))
                        .takeIf { it >= 0 } ?: (SHELF_ORDER.size)
                }.mapNotNull { name ->
                    runCatching {
                        BundledLut(
                            name,
                            context.assets.open("$BUNDLED_DIR/$name")
                                .bufferedReader().use { it.readText() }
                        )
                    }.getOrNull()
                }
            }
        }
    )

    private val dir = File(root, "luts").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(LutEntry.serializer())

    private val _entries = MutableStateFlow<List<LutEntry>>(emptyList())
    override val entries: StateFlow<List<LutEntry>> = _entries.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<LutId, ImageBitmap>>(emptyMap())
    override val thumbnails: StateFlow<Map<LutId, ImageBitmap>> = _thumbnails.asStateFlow()

    override val previewSource: StateFlow<ImageBitmap?> =
        MutableStateFlow(thumbnailer?.sourceImage).asStateFlow()

    /**
     * Rendered here, while the parsed CubeLut is still in hand. Keeping the
     * CubeLut around to render lazily would cost 430 KB per LUT (33 cubed x 3
     * floats); the thumbnail it produces is 98 KB and is what actually gets
     * drawn.
     */
    private fun thumbnail(id: LutId, lut: tech.filmshift.filmshift.lut.CubeLut, isLogConversion: Boolean) {
        val image = thumbnailer?.render(lut, isLogConversion) ?: return
        _thumbnails.value = _thumbnails.value + (id to image)
    }

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        // Built-ins first: they are the shelf a new user sees before importing
        // anything, and they must be registered with the engine before any
        // project opens for the same reason imported LUTs are.
        val builtIn = readBundled().mapNotNull { bundled ->
            val id = builtInId(bundled.fileName)
            CubeParser.parse(bundled.text).map { lut ->
                val isLogConversion = LutClassifier.classify(bundled.text, lut, bundled.fileName)
                engine?.uploadLut(id, lut)
                thumbnail(id, lut, isLogConversion)
                LutEntry(
                    id = id,
                    name = lut.title?.takeIf { it.isNotBlank() }
                        ?: bundled.fileName.substringBeforeLast('.'),
                    fileName = bundled.fileName,
                    isLogConversion = isLogConversion,
                    category = LutClassifier.declaredCategory(bundled.text).toLutCategory(),
                    isBuiltIn = true
                )
            }.getOrNull()
        }

        val list = runCatching { json.decodeFromString(serializer, indexFile.readText()) }
            .getOrElse { emptyList() }

        // Re-parse and re-register so the engine has every LUT after a cold
        // start, and drop anything whose file has gone — an entry that renders
        // nothing when tapped is worse than no entry.
        val alive = list.filter { entry ->
            val f = File(dir, "${entry.id.value}.cube")
            f.exists() && CubeParser.parse(f.readText())
                .onSuccess { lut ->
                    engine?.uploadLut(entry.id, lut)
                    thumbnail(entry.id, lut, entry.isLogConversion)
                }
                .isSuccess
        }
        _entries.value = builtIn + alive
        if (alive.size != list.size) writeIndex(alive)
    }

    override suspend fun import(uri: String, fileName: String): Result<LutEntry> =
        runCatching { readUri(uri) }.fold(
            onSuccess = { importText(it, fileName) },
            // A SAF read can fail on a revoked grant or a provider that dies
            // mid-read. Surfacing it as a Result keeps the panel's error path
            // the same for "could not read" and "could not parse".
            onFailure = { Result.failure(IllegalStateException("Couldn't read that file.", it)) }
        )

    suspend fun importText(text: String, fileName: String): Result<LutEntry> =
        withContext(Dispatchers.IO) {
            CubeParser.parse(text).map { lut ->
                // Random, not timestamp+hash: importing the same file twice in
                // the same millisecond would otherwise reuse one id and clobber
                // the first entry's .cube on disk.
                val id = LutId("lut_${UUID.randomUUID()}")
                File(dir, "${id.value}.cube").writeText(text)
                val isLogConversion = LutClassifier.classify(text, lut, fileName)
                val entry = LutEntry(
                    id = id,
                    name = lut.title?.takeIf { it.isNotBlank() }
                        ?: fileName.substringBeforeLast('.'),
                    fileName = fileName,
                    isLogConversion = isLogConversion,
                    category = LutClassifier.declaredCategory(text).toLutCategory()
                )
                engine?.uploadLut(id, lut)
                thumbnail(id, lut, isLogConversion)
                _entries.value = _entries.value + entry
                writeIndex(_entries.value)
                entry
            }
        }

    fun delete(id: LutId) {
        // Built-ins have no file in filesDir and are rebuilt from assets on the
        // next launch, so deleting one would remove it from the shelf until
        // restart and then bring it back — worse than not offering it.
        if (_entries.value.firstOrNull { it.id == id }?.isBuiltIn == true) return
        File(dir, "${id.value}.cube").delete()
        _entries.value = _entries.value.filterNot { it.id == id }
        _thumbnails.value = _thumbnails.value - id
        writeIndex(_entries.value)
        engine?.releaseLut(LutHandle(id))
    }

    /**
     * Derived from the file name, so it survives reinstalls and reorderings.
     * A random id would break every saved project referencing a built-in the
     * moment the app was reinstalled, because the look would point at an id
     * that no longer exists.
     */
    private fun builtInId(fileName: String) =
        LutId("$BUILTIN_PREFIX${fileName.substringBeforeLast('.')}")

    private fun writeIndex(list: List<LutEntry>) {
        // Built-ins never enter index.json: they come from the APK, and
        // persisting them would resurrect a look that a later release removed.
        indexFile.writeText(json.encodeToString(serializer, list.filterNot { it.isBuiltIn }))
    }

    companion object {
        const val BUNDLED_DIR = "luts"
        const val BUILTIN_PREFIX = "builtin_"

        /**
         * Shelf order for the bundled looks. Deliberately not alphabetical —
         * this is the order they appear in the Look panel.
         */
        val SHELF_ORDER = listOf(
            // Warm and forgiving first — the ones most footage suits.
            "halide-warm",
            "amber-kinetic",
            "ember-tungsten",
            "neon-tungsten",
            "nightfall-teal",
            "chrome-sunset",
            "sunbleach-matte",
            // Skin-first creative looks, ordered neutral to stylized.
            "skin-neutral",
            "warm-window",
            "rose-editorial",
            "afterlight-portrait",
            // Log-input looks: unlike everything above, these are genuine
            // log-to-film conversions and expect log/flat footage, not
            // Rec.709 — applying one to already-graded footage crushes
            // contrast (TransferAdvice warns on this mismatch). Grouped
            // together rather than interleaved with their Rec.709
            // counterparts so the distinction reads clearly on the shelf.
            "golden-hour",
            "blue-hour",
            "kinetic-flare",
            // Strongest and least forgiving last: these need a well-exposed
            // source, and a shelf that opens on them reads as broken.
            "bleach-steel",
            "silver-mono"
        )

        /** Test constructor: no Context, no engine, no content resolver. */
        fun forTesting(root: File, bundled: List<BundledLut> = emptyList()) =
            LutLibrary(
                root,
                engine = null,
                readUri = { error("unused") },
                readBundled = { bundled }
            )
    }
}
