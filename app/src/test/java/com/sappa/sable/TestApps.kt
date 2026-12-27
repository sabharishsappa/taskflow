package com.sappa.sable

import com.sappa.sable.apps.SearchText
import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.AppKey

internal fun app(
    label: String,
    original: String = label,
    packageName: String = "test.${original.filter { it.isLetterOrDigit() }}",
    className: String = "Main",
    user: Long = 0L,
) = AppEntry(
    key = AppKey(packageName, className, user),
    label = label,
    originalLabel = original,
    isSystem = false,
    isOtherProfile = user != 0L,
    installedAt = 0L,
    revision = 0,
    search = SearchText.of(label, original),
)
