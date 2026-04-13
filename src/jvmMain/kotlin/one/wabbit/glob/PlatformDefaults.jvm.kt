// SPDX-License-Identifier: AGPL-3.0-or-later

package one.wabbit.glob

internal actual fun platformDefaultCaseSensitive(): Boolean {
    val osName = System.getProperty("os.name").lowercase()
    return !osName.contains("win")
}
