package com.konkuk.ma.domain.matching.api.response

import com.konkuk.ma.domain.matching.domain.TargetInfoStatus

class TargetInfoStatusResponse(
    val hasRegisteredTarget: Boolean,
    val targetInfoCount: Int,
) {
    companion object {
        fun from(status: TargetInfoStatus): TargetInfoStatusResponse {
            return TargetInfoStatusResponse(
                hasRegisteredTarget = status.hasRegisteredTarget(),
                targetInfoCount = status.targetInfoCount(),
            )
        }
    }
}
