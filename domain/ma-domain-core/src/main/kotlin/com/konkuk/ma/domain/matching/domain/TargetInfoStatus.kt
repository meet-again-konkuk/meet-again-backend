package com.konkuk.ma.domain.matching.domain

class TargetInfoStatus(
    private val count: Int,
) {
    fun hasRegisteredTarget(): Boolean = count > 0

    fun targetInfoCount(): Int = count
}
