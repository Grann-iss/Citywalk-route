package com.citywalk.app.domain

/** First outdoor recording policy. Tune with annotated field tests, not from map appearance alone. */
object TrackQualityPolicy {
    // 30 m admitted several known drift points in the 2026-12-14 housing-area test.
    const val MAX_GPS_ACCURACY_METERS = 15f
    // A complete callback outage and an outage of usable track points have different risks.
    const val RAW_CALLBACK_GAP_MS = 60_000L
    const val ACCEPTED_POINT_GAP_MS = 30_000L
    // Existing safeguard. Mixed-mode speed policy needs separate walking/cycling field evidence.
    const val MAX_DERIVED_SPEED_METERS_PER_SECOND = 8.0
}
