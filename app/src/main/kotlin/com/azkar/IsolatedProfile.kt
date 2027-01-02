package com.azkar

/** A local Gradle launch must never take ownership of the installed desktop application. */
internal val isolatedProfile: Boolean = java.lang.Boolean.getBoolean("azkar.isolated")
