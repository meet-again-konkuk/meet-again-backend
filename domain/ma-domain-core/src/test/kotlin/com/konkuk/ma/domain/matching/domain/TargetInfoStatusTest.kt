package com.konkuk.ma.domain.matching.domain

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class TargetInfoStatusTest : FunSpec({

    context("hasRegisteredTarget") {

        test("등록한 대상이 0개이면 false를 반환한다") {
            val status = TargetInfoStatus(count = 0)

            status.hasRegisteredTarget().shouldBeFalse()
        }

        test("등록한 대상이 1개이면 true를 반환한다") {
            val status = TargetInfoStatus(count = 1)

            status.hasRegisteredTarget().shouldBeTrue()
        }

        test("등록한 대상이 여러 개이면 true를 반환한다") {
            val status = TargetInfoStatus(count = 3)

            status.hasRegisteredTarget().shouldBeTrue()
        }
    }

    context("targetInfoCount") {

        test("등록한 대상이 없으면 0을 반환한다") {
            val status = TargetInfoStatus(count = 0)

            status.targetInfoCount() shouldBe 0
        }

        test("등록한 대상 수를 그대로 반환한다") {
            val count = 3
            val status = TargetInfoStatus(count = count)

            status.targetInfoCount() shouldBe count
        }
    }
})
