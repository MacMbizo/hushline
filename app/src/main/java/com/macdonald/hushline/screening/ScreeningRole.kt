package com.macdonald.hushline.screening

import android.app.role.RoleManager
import android.content.Context

/** True when Android sends incoming calls to Hushline. */
fun holdsScreeningRole(context: Context): Boolean =
    context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
