package com.citywalk.app.domain

/** A diagnostic only. The GPS acceptance policy still uses its existing wall-clock rules. */
fun elapsedRegressionNs(previousEpochId: String?, previousNs: Long?,
                        currentEpochId: String?, currentNs: Long): Long? {
    if (previousEpochId == null || previousEpochId != currentEpochId || previousNs == null) return null
    return (previousNs - currentNs).takeIf { it > 0 }
}
