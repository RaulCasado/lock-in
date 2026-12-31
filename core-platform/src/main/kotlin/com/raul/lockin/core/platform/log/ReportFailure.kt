package com.raul.lockin.core.platform.log

import java.util.logging.Level
import java.util.logging.Logger

fun reportFailure(tag: String, error: Throwable) {
    Logger.getLogger(tag).log(Level.WARNING, error::class.java.simpleName, error)
}
