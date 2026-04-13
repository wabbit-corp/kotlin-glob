// SPDX-License-Identifier: AGPL-3.0-or-later

package one.wabbit.glob

import kotlinx.io.files.Path
import one.wabbit.filesystem.Filesystem
import one.wabbit.filesystem.TraversalOptions
import one.wabbit.fnmatch.Fnmatch

object Globber {

    data class Options(
        val recursive: Boolean = true,
        val includeHidden: Boolean = false,
        val caseSensitive: Boolean = platformDefaultCaseSensitive(),
        val directoriesOnlyOverride: Boolean? = null,
    )

    fun expand(
        pattern: String,
        options: Options = Options(),
    ): Sequence<Path> {
        val normalizedPattern = normalizeSeparators(pattern)
        val (base, relativePattern, autoDirectoriesOnly) = splitBaseAndRelPattern(normalizedPattern)
        if (!Filesystem.exists(base)) {
            return emptySequence()
        }

        val directoriesOnly = options.directoriesOnlyOverride ?: autoDirectoriesOnly
        val matcher =
            Fnmatch.compile(
                relativePattern,
                Fnmatch.Options(
                    recursive = options.recursive,
                    includeHidden = options.includeHidden,
                    caseSensitive = options.caseSensitive,
                ),
            )
        val traversalOptions = TraversalOptions(maxDepth = maxDepthHint(relativePattern, options))

        return Filesystem
            .walkSequence(base, traversalOptions)
            .filter { candidate ->
                val relativePath = relativePath(base, candidate)
                matcher.matches(relativePath) && (!directoriesOnly || Filesystem.stat(candidate).isDirectory)
            }
            .sortedBy { normalizeSeparators(it.toString()) }
    }

    private data class BaseRel(
        val base: Path,
        val relativePattern: String,
        val directoriesOnly: Boolean,
    )

    private fun splitBaseAndRelPattern(pattern: String): BaseRel {
        val directoriesOnly = pattern.endsWith('/')
        val magicIndex = pattern.indexOfFirst { it == '*' || it == '?' || it == '[' }
        if (magicIndex == -1) {
            val normalized = trimTrailingSeparators(pattern)
            val lastSeparator = normalized.lastIndexOf('/')
            val baseText =
                when {
                    lastSeparator < 0 -> "."
                    lastSeparator == 0 -> normalized.substring(0, 1)
                    else -> normalized.substring(0, lastSeparator)
                }
            val relative = if (lastSeparator < 0) normalized else normalized.substring(lastSeparator + 1)
            return BaseRel(Path(if (baseText.isEmpty()) "." else baseText), relative, directoriesOnly)
        }

        val literalPrefix = pattern.substring(0, magicIndex)
        val candidateBaseText = trimTrailingSeparators(literalPrefix)
        if (candidateBaseText.isNotEmpty()) {
            val candidateBase = Path(candidateBaseText)
            if (Filesystem.stat(candidateBase).isDirectory) {
                return BaseRel(
                    base = candidateBase,
                    relativePattern = pattern.substring(literalPrefix.length).trimStart('/'),
                    directoriesOnly = directoriesOnly,
                )
            }
        }

        val lastSeparator = literalPrefix.lastIndexOf('/')
        val baseText =
            when {
                lastSeparator < 0 -> "."
                lastSeparator == 0 -> pattern.substring(0, 1)
                else -> pattern.substring(0, lastSeparator)
            }
        val relative = if (lastSeparator < 0) pattern else pattern.substring(lastSeparator + 1)
        return BaseRel(Path(if (baseText.isEmpty()) "." else baseText), relative, directoriesOnly)
    }

    private fun relativePath(
        base: Path,
        candidate: Path,
    ): String {
        val baseText = trimTrailingSeparators(normalizeSeparators(base.toString()))
        val candidateText = trimTrailingSeparators(normalizeSeparators(candidate.toString()))
        if (candidateText == baseText) {
            return ""
        }
        if (baseText == "." || baseText.isEmpty()) {
            return candidateText.removePrefix("./")
        }

        val basePrefix = if (baseText.endsWith("/")) baseText else "$baseText/"
        return if (candidateText.startsWith(basePrefix)) {
            candidateText.removePrefix(basePrefix)
        } else {
            candidateText
        }
    }

    private fun maxDepthHint(
        relativePattern: String,
        options: Options,
    ): Int {
        if (options.recursive && relativePattern.contains("**")) {
            return Int.MAX_VALUE
        }
        if (relativePattern.isEmpty()) {
            return 0
        }
        return relativePattern.split('/').size.coerceAtLeast(1)
    }

    private fun normalizeSeparators(value: String): String = value.replace('\\', '/')

    private fun trimTrailingSeparators(value: String): String {
        val rootLength = rootLength(value)
        var endExclusive = value.length
        while (endExclusive > rootLength && value[endExclusive - 1] == '/') {
            endExclusive -= 1
        }
        return value.substring(0, endExclusive)
    }

    private fun rootLength(value: String): Int {
        if (value.isEmpty()) {
            return 0
        }
        if (value.startsWith("//")) {
            val serverSeparator = value.indexOf('/', startIndex = 2)
            if (serverSeparator < 0) {
                return value.length
            }
            val shareSeparator = value.indexOf('/', startIndex = serverSeparator + 1)
            return if (shareSeparator < 0) value.length else shareSeparator
        }
        if (value.length >= 3 && value[1] == ':' && value[2] == '/') {
            return 3
        }
        if (value.length >= 2 && value[1] == ':') {
            return 2
        }
        return if (value[0] == '/') 1 else 0
    }
}
