package tech.filmshift.filmshift.data

import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LutLibraryTest {

    @get:Rule val temp = TemporaryFolder()

    private fun identityCube(size: Int = 17) = buildString {
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size)
            appendLine("${r / d} ${g / d} ${b / d}")
    }

    @Test fun import_parsesStoresAndRegisters() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val entry = lib.importText(identityCube(), "Kodak 2383.cube").getOrThrow()
        assertEquals("Kodak 2383", entry.name)
        assertTrue(lib.entries.value.any { it.id == entry.id })
        assertTrue(java.io.File(temp.root, "luts/${entry.id.value}.cube").exists())
    }

    @Test fun import_rejectsA1dLut_withAUsefulMessage() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val err = lib.importText("LUT_1D_SIZE 1024\n0 0 0\n", "bad.cube").exceptionOrNull()!!
        assertTrue(err.message!!.contains("1D"))
        assertTrue(lib.entries.value.isEmpty())
    }

    @Test fun import_tagsLogConversionLuts() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val a = lib.importText(identityCube(), "SLog3_to_Rec709.cube").getOrThrow()
        val b = lib.importText(identityCube(), "Warm Fade.cube").getOrThrow()
        assertTrue(a.isLogConversion)
        assertFalse(b.isLogConversion)
    }

    @Test fun import_readsExplicitPortraitCategory() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val text = "# FILMSHIFT_CATEGORY portrait\n" + identityCube()
        val entry = lib.importText(text, "People.cube").getOrThrow()
        assertEquals(LutCategory.PORTRAIT, entry.category)
    }

    @Test fun loadAll_restoresPreviousImports() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        lib.importText(identityCube(), "A.cube").getOrThrow()
        val fresh = LutLibrary.forTesting(temp.root)
        fresh.loadAll()
        assertEquals(1, fresh.entries.value.size)
    }

    /**
     * Two imports in the same millisecond must not collide. The plan's id was
     * timestamp + fileName.hashCode(), which is stable per name — importing the
     * same file twice would overwrite the first entry's .cube on disk.
     */
    @Test fun importingTheSameFileTwice_producesTwoDistinctEntries() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val a = lib.importText(identityCube(), "Same.cube").getOrThrow()
        val b = lib.importText(identityCube(), "Same.cube").getOrThrow()
        assertTrue(a.id != b.id, "ids collided: ${a.id}")
        assertEquals(2, lib.entries.value.size)
        assertTrue(java.io.File(temp.root, "luts/${a.id.value}.cube").exists())
        assertTrue(java.io.File(temp.root, "luts/${b.id.value}.cube").exists())
    }

    /**
     * A LUT file deleted or corrupted out from under us must drop out of the
     * library rather than sitting there as an entry that silently renders
     * nothing when selected.
     */
    @Test fun loadAll_dropsEntriesWhoseFileVanished() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val gone = lib.importText(identityCube(), "Gone.cube").getOrThrow()
        lib.importText(identityCube(), "Kept.cube").getOrThrow()
        assertTrue(java.io.File(temp.root, "luts/${gone.id.value}.cube").delete())

        val fresh = LutLibrary.forTesting(temp.root)
        fresh.loadAll()
        assertEquals(listOf("Kept"), fresh.entries.value.map { it.name })
    }

    private fun bundled(vararg names: String) =
        names.map { BundledLut(it, "TITLE \"${it.substringBeforeLast('.')}\"\n" + identityCube()) }

    @Test fun bundledPortraitLut_keepsItsCategory() = runTest {
        val text = "# FILMSHIFT_CATEGORY portrait\nTITLE \"Skin Neutral\"\n" + identityCube()
        val lib = LutLibrary.forTesting(temp.root, listOf(BundledLut("skin-neutral.cube", text)))
        lib.loadAll()
        assertEquals(LutCategory.PORTRAIT, lib.entries.value.single().category)
    }

    @Test fun bundledLuts_appearFirstAndAreMarkedBuiltIn() = runTest {
        val lib = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
        lib.importText(identityCube(), "Mine.cube").getOrThrow()
        lib.loadAll()

        assertEquals(listOf("halide-warm", "Mine"), lib.entries.value.map { it.name })
        assertTrue(lib.entries.value.first().isBuiltIn)
        assertFalse(lib.entries.value.last().isBuiltIn)
    }

    /**
     * The id must come from the file name, not be generated. A saved project
     * stores only the LutId, so a random id would leave every clip graded with
     * a built-in pointing at nothing after a reinstall.
     */
    @Test fun builtInIds_areStableAcrossInstances() = runTest {
        val first = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
            .apply { loadAll() }.entries.value.single().id
        val second = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
            .apply { loadAll() }.entries.value.single().id
        assertEquals(first, second)
    }

    /**
     * Built-ins come from the APK. Persisting them would resurrect a look that
     * a later release deleted, and would double it up on the next launch.
     */
    @Test fun builtInsAreNotWrittenToTheIndex() = runTest {
        val lib = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
        lib.loadAll()
        lib.importText(identityCube(), "Mine.cube").getOrThrow()

        val index = java.io.File(temp.root, "luts/index.json").readText()
        assertTrue(index.contains("Mine"), index)
        assertFalse(index.contains("halide-warm"), index)

        // And the shelf must not grow on a second launch.
        val fresh = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
        fresh.loadAll()
        assertEquals(2, fresh.entries.value.size)
    }

    @Test fun deletingABuiltIn_isIgnored() = runTest {
        val lib = LutLibrary.forTesting(temp.root, bundled("halide-warm.cube"))
        lib.loadAll()
        lib.delete(lib.entries.value.single().id)
        assertEquals(1, lib.entries.value.size)
    }

    /** A corrupt bundled file must not take the whole shelf down with it. */
    @Test fun anUnparseableBundledLut_isSkipped() = runTest {
        val lib = LutLibrary.forTesting(
            temp.root,
            listOf(BundledLut("broken.cube", "LUT_3D_SIZE 4\n0 0 0\n")) +
                bundled("halide-warm.cube")
        )
        lib.loadAll()
        assertEquals(listOf("halide-warm"), lib.entries.value.map { it.name })
    }

    @Test fun delete_removesTheEntryAndTheFile() = runTest {
        val lib = LutLibrary.forTesting(temp.root)
        val entry = lib.importText(identityCube(), "Doomed.cube").getOrThrow()
        lib.delete(entry.id)
        assertTrue(lib.entries.value.isEmpty())
        assertFalse(java.io.File(temp.root, "luts/${entry.id.value}.cube").exists())
    }
}
