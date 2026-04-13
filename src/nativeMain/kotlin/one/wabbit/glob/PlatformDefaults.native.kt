// SPDX-License-Identifier: AGPL-3.0-or-later

package one.wabbit.glob

import kotlin.native.OsFamily
import kotlin.native.Platform

internal actual fun platformDefaultCaseSensitive(): Boolean = Platform.osFamily != OsFamily.WINDOWS
