package com.raul.lockin.core.domain.rules

import com.raul.lockin.core.model.rules.AppSurfaceRules

object RuleVersionPolicy {

    fun isUsable(rules: AppSurfaceRules, installedVersionCode: Long?): Boolean {
        val verified = rules.verifiedVersionCode ?: return true
        return installedVersionCode == verified
    }
}
