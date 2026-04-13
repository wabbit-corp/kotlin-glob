// SPDX-License-Identifier: LicenseRef-Wabbit-Public-Test-License-1.1

package one.wabbit.glob

import kotlinx.io.files.Path
import one.wabbit.filesystem.Filesystem
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlobberTest {

    @Test
    fun nonRecursiveStarStaysInOneDirectory() = withTempDir { root ->
        write(root, "a.txt", "A")
        write(root, "b.kt", "B")
        write(root, "sub/c.txt", "C")

        val pattern = child(root, "*.txt").toString()
        val got = Globber.expand(pattern).map(::normalizedPath).toList()

        assertContentEquals(listOf(normalizedPath(child(root, "a.txt"))), got)
    }

    @Test
    fun doubleStarFindsNestedFiles() = withTempDir { root ->
        write(root, "a.kt", "A")
        write(root, "x/y/z/b.kt", "B")
        write(root, "x/y/z/c.txt", "C")

        val pattern = child(root, "**/*.kt").toString()
        val got = Globber.expand(pattern).map(::normalizedPath).toList()

        assertContentEquals(
            listOf(
                normalizedPath(child(root, "a.kt")),
                normalizedPath(child(root, "x/y/z/b.kt")),
            ),
            got,
        )
    }

    @Test
    fun dotfilesAreExcludedByDefault() = withTempDir { root ->
        write(root, ".dotfile", "hidden")
        write(root, ".hidden/inner.txt", "secret")
        write(root, "shown.txt", "ok")

        val pattern = child(root, "**/*").toString()
        val got = Globber.expand(pattern).map(::fileName).toSet()

        assertTrue("shown.txt" in got)
        assertFalse(".dotfile" in got)
        assertFalse("inner.txt" in got)
    }

    @Test
    fun dotfilesAreIncludedWhenRequested() = withTempDir { root ->
        write(root, ".dotfile", "hidden")
        write(root, ".hidden/inner.txt", "secret")
        write(root, "shown.txt", "ok")

        val pattern = child(root, "**/*").toString()
        val got = Globber.expand(pattern, Globber.Options(includeHidden = true)).map(::fileName).toSet()

        assertTrue(".dotfile" in got)
        assertTrue("inner.txt" in got)
        assertTrue("shown.txt" in got)
    }

    @Test
    fun characterClassesAndNegationWork() = withTempDir { root ->
        write(root, "classes/a.txt", "A")
        write(root, "classes/b.txt", "B")
        write(root, "classes/c.txt", "C")
        write(root, "classes/d.txt", "D")

        val ranged =
            Globber.expand(child(root, "classes/[a-c].txt").toString()).map(::fileName).toList()
        val negated =
            Globber.expand(child(root, "classes/[!a].txt").toString()).map(::fileName).toList()

        assertContentEquals(listOf("a.txt", "b.txt", "c.txt"), ranged)
        assertContentEquals(listOf("b.txt", "c.txt", "d.txt"), negated)
    }

    @Test
    fun trailingSlashMeansDirectoriesOnly() = withTempDir { root ->
        makeDir(root, "src")
        makeDir(root, "src/a")
        makeDir(root, "src/a/b")
        write(root, "src/a/Main.kt", "// x")

        val pattern = "${child(root, "src/**").toString()}/"
        val got = Globber.expand(pattern).map(::normalizedPath).toSet()

        assertTrue(normalizedPath(child(root, "src")) in got)
        assertTrue(normalizedPath(child(root, "src/a")) in got)
        assertTrue(normalizedPath(child(root, "src/a/b")) in got)
        assertFalse(normalizedPath(child(root, "src/a/Main.kt")) in got)
    }

    @Test
    fun caseInsensitiveMatchingWhenRequested() = withTempDir { root ->
        write(root, "Foo/Bar.KT", "// hi")

        val pattern = child(root, "**/*.kt").toString()
        val sensitive = Globber.expand(pattern, Globber.Options(caseSensitive = true)).map(::fileName).toList()
        val insensitive =
            Globber.expand(pattern, Globber.Options(caseSensitive = false)).map(::fileName).toList()

        assertTrue(sensitive.isEmpty())
        assertContentEquals(listOf("Bar.KT"), insensitive)
    }

    @Test
    fun backslashPatternsAreNormalized() = withTempDir { root ->
        write(root, "src/main/App.kt", "x")

        val pattern = child(root, "src/**/App.kt").toString().replace('/', '\\')
        val results = Globber.expand(pattern).map(::normalizedPath).toList()

        assertContentEquals(listOf(normalizedPath(child(root, "src/main/App.kt"))), results)
    }

    @Test
    fun literalPrefixMustStayDirectoryBased() = withTempDir { root ->
        write(root, "prefix", "marker")
        write(root, "prefix-a.txt", "A")
        write(root, "prefix-b.txt", "B")

        val pattern = child(root, "prefix*.txt").toString()
        val got = Globber.expand(pattern).map(::fileName).toList()

        assertContentEquals(listOf("prefix-a.txt", "prefix-b.txt"), got)
    }

    private inline fun withTempDir(block: (Path) -> Unit) {
        val directory = Filesystem.createTempDirectory(prefix = "globber-test-")
        try {
            block(directory)
        } finally {
            Filesystem.delete(directory, recursive = true, ignoreMissing = true)
        }
    }

    private fun write(
        root: Path,
        relative: String,
        content: String,
    ) {
        Filesystem.writeAllBytes(
            path = child(root, relative),
            bytes = content.encodeToByteArray(),
            createParentDirectories = true,
        )
    }

    private fun makeDir(
        root: Path,
        relative: String,
    ) {
        Filesystem.createDirectories(child(root, relative))
    }

    private fun child(
        root: Path,
        relative: String,
    ): Path {
        val cleanedRoot = root.toString().trimEnd('/', '\\')
        val cleanedRelative = relative.replace('\\', '/')
        return Path("$cleanedRoot/$cleanedRelative")
    }

    private fun normalizedPath(path: Path): String = path.toString().replace('\\', '/')

    private fun fileName(path: Path): String = normalizedPath(path).substringAfterLast('/')
}
