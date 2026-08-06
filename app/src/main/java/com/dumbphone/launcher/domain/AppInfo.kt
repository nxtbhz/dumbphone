package com.dumbphone.launcher.domain

import android.content.ComponentName
import android.os.UserHandle

data class AppInfo(
    val packageName: String,
    val label: String,
    val componentName: ComponentName,
    val user: UserHandle
) {
    val stableId: String
        get() = "${user.hashCode()}:${componentName.flattenToString()}"
}
